package io.onegitvault.app.ui

import android.app.Application
import android.content.Context
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.onegitvault.app.VaultReleaseWidgetProvider
import io.onegitvault.app.TrendingWidgetProvider
import io.onegitvault.app.data.*
import io.onegitvault.app.rust.NativeRepository
import io.onegitvault.app.rust.RustJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.util.UUID
import androidx.compose.runtime.Stable

@Stable
data class MainUiState(
    val activeTab: MainTab = MainTab.DISCOVER,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val compactCards: Boolean = false,
    val meta: AppMetaBundle = AppMetaBundle(),

    // ─── Discover / Main Page (Explore: Android, Global & Trending) ───
    val discoverMode: String = "apk",       // "apk" | "global" | "trending"
    val isApkScope: Boolean = true,
    val discoverCategory: String = "android-apks",
    val discoverSort: String = "stars",
    val discoverPeriod: String = "today",
    val discoverMinStars: Long = 0L,
    val discoverLanguage: String = "",
    val discoverSearchQuery: String = "",
    val morningBriefDismissedToday: Boolean = false,
    val discoverRepos: List<Repository> = emptyList(),
    val discoverPage: Int = 1,
    val discoverHasMore: Boolean = true,
    val discoverLoading: Boolean = false,
    val discoverLoadingMore: Boolean = false,
    val discoverIsCached: Boolean = false,
    val searchHistory: List<String> = emptyList(),

    // ─── Dedicated Android APK Store Tab ───
    val androidCategory: String = "android-apks",
    val androidSort: String = "stars",
    val androidLanguage: String = "",
    val androidSearchQuery: String = "",
    val androidRepos: List<Repository> = emptyList(),
    val androidPage: Int = 1,
    val androidHasMore: Boolean = true,
    val androidLoading: Boolean = false,
    val androidLoadingMore: Boolean = false,
    val androidEnrichingApks: Boolean = false,
    val androidOnlyReadyApks: Boolean = false,

    // ─── Trending (Unified into Main Page "Trending" filter) ───
    val trendingScope: String = "apk",
    val trendingPeriod: String = "daily",
    val trendingLanguage: String = "",
    val trendingRepos: List<Repository> = emptyList(),
    val trendingLoading: Boolean = false,

    // ─── Spotlight Tab ───
    val spotlightKeyword: String = "",
    val spotlightSort: String = "today",
    val spotlightRepos: List<Repository> = emptyList(),
    val spotlightPage: Int = 1,
    val spotlightLoading: Boolean = false,
    val readmeSummaries: Map<String, ReadmeSummary> = emptyMap(),

    // ─── AI Lab Tab ───
    val aiLabSection: String = "mcp",       // "mcp" | "eval"
    val mcpSubTab: String = "repos",        // "repos" | "workbench"
    val evalSubTab: String = "repos",       // "repos" | "workbench"
    val mcpFilter: String = "all",
    val evalFilter: String = "all",
    val aiLabSearch: String = "",
    val aiLabSort: String = "today",
    val mcpRepos: List<Repository> = emptyList(),
    val evalRepos: List<Repository> = emptyList(),
    val mcpPage: Int = 1,
    val mcpHasMore: Boolean = true,
    val evalPage: Int = 1,
    val evalHasMore: Boolean = true,
    val aiLabLoading: Boolean = false,
    val aiLabLoadingMore: Boolean = false,
    // MCP Builder form
    val mcpDomainId: String = "database",
    val mcpStack: String = "fastmcp",
    val mcpServerName: String = "niche-db-mcp",
    val mcpTransport: String = "stdio",
    val mcpTargetHint: String = "./data/analytics.duckdb",
    val mcpArtifact: McpArtifact = McpArtifact(),
    // Eval Generator form
    val evalDomainId: String = "rag",
    val evalVectors: List<String> = listOf("prompt-injection", "hallucination-trap", "multilingual-bidi", "format-boundary", "tool-abuse"),
    val evalCount: Int = 1000,
    val evalSeed: Int = 42,
    val evalCustomContext: String = "",
    val evalVectorPreviewFilter: String = "all",
    val generatedSuite: GeneratedSuiteBundle? = null,
    val probeEndpointUrl: String = "http://localhost:11434/v1/chat/completions",
    val probeModel: String = "llama3.2",
    val probeApiKey: String = "",
    val probeRunning: Boolean = false,
    val probeResults: List<ProbeExecutionResult> = emptyList(),

    // ─── Vault & Collaborative Watch Rooms ───
    val vaultSubTab: String = "saved",      // "saved" | "recent" | "starred" | "watch" | "friends"
    val vaultSearchQuery: String = "",
    val bookmarks: List<Repository> = emptyList(),
    val viewHistory: List<Repository> = emptyList(),
    val folders: List<VaultFolder> = emptyList(),
    val selectedFolderId: String? = null,
    val annotations: Map<String, VaultAnnotation> = emptyMap(),
    val installedApps: List<InstalledAppSummary> = emptyList(),
    val selectedMcpConfigRepos: List<Repository> = emptyList(),
    val starredRepos: List<Repository> = emptyList(),
    val starredLoading: Boolean = false,
    val watchedRepos: List<Repository> = emptyList(),
    val watchedLoading: Boolean = false,
    val radarTags: Map<String, Pair<String, Boolean>> = emptyMap(),
    val radarChecking: Boolean = false,
    val sharedRooms: List<SharedVaultRoom> = emptyList(),
    val selectedRoomId: String? = null,
    val mergedRoomRepos: List<MergedSharedRepo> = emptyList(),
    val sharedRoomLoading: Boolean = false,
    val sharedRoomStatus: String = "",
    val personalGistId: String = "",
    val gistSyncing: Boolean = false,

    // ─── Habit & Dev DNA ───
    val habitSnapshot: DevDnaSnapshot = DevDnaSnapshot(),
    val streakMilestoneMsg: String? = null,

    // ─── User, Auth & Modals ───
    val user: GitHubUserProfile? = null,
    val isSignedIn: Boolean = false,
    val rateLimit: RateLimitInfo = RateLimitInfo(),
    val interests: List<String> = emptyList(),
    val detailRepo: Repository? = null,
    val detailBundle: RepoDetailBundle? = null,
    val detailLoading: Boolean = false,
    val detailIsOfflineSnapshot: Boolean = false,
    val translatedReadmes: Map<String, String> = emptyMap(),
    val showTranslatedReadme: Boolean = false,
    val translatingReadme: Boolean = false,
    val showSettingsDialog: Boolean = false,
    val showDevDnaDialog: Boolean = false,
    val showAuthDialog: Boolean = false,
    val showInterestsDialog: Boolean = false,
    val coWatchTargetRepo: Repository? = null,
    val updateInfo: AppUpdateInfo? = null,
    val checkingUpdate: Boolean = false,
    val oauthClientId: String = "",
    val deviceSession: DeviceCodeSession? = null,
    val authStatusMsg: String = "",
    val toastMsg: String? = null,

    // ─── High-Impact Vault, Security Guard & Discovery Extensions ───
    val desktopQueueFilter: Boolean = false,
    val appDiscoverMatches: List<InstalledAppRepoMatch> = emptyList(),
    val appDiscoverScanning: Boolean = false,
    val pendingApkInstall: Pair<java.io.File, ApkSecurityAudit>? = null,
    val publishingAwesome: Boolean = false,
    val publishedAwesomeUrl: String? = null,
    val apkDownloadState: ApkDownloadState? = null,
    val showUpdateDialog: Boolean = false,
    val translatedSpotlightSummaries: Map<Long, ReadmeSummary> = emptyMap(),
    val spotlightTranslatedIds: Set<Long> = emptySet(),
    val translatingSpotlightId: Long? = null,
    val cacheBrainStats: CacheBrainTelemetry = CacheBrainTelemetry(),
    val runtimeWarningTitle: String? = null,
    val runtimeWarningBody: String? = null,
)

internal object VaultBatchOps {
    fun removeBookmarks(
        bookmarks: List<Repository>,
        folders: List<VaultFolder>,
        repoIds: Set<Long>,
    ): Pair<List<Repository>, List<VaultFolder>> {
        if (repoIds.isEmpty()) return bookmarks to folders
        val nextBookmarks = bookmarks.filterNot { repoIds.contains(it.id) }
        val nextFolders = folders.map { folder ->
            val filtered = folder.repoIds.filterNot { repoIds.contains(it) }
            if (filtered.size == folder.repoIds.size) folder else folder.copy(repoIds = filtered)
        }
        return nextBookmarks to nextFolders
    }

    fun moveToFolder(
        folders: List<VaultFolder>,
        repoIds: Set<Long>,
        targetFolderId: String,
        sourceFolderId: String? = null,
    ): List<VaultFolder> {
        if (repoIds.isEmpty()) return folders
        val orderedIds = repoIds.toList()
        return folders.map { folder ->
            when {
                folder.id == targetFolderId -> {
                    val merged = (folder.repoIds + orderedIds).distinct()
                    folder.copy(repoIds = merged)
                }
                sourceFolderId != null && sourceFolderId != targetFolderId && folder.id == sourceFolderId -> {
                    folder.copy(repoIds = folder.repoIds.filterNot { repoIds.contains(it) })
                }
                else -> folder
            }
        }
    }

    fun removeFromFolder(
        folders: List<VaultFolder>,
        repoIds: Set<Long>,
        folderId: String,
    ): List<VaultFolder> {
        if (repoIds.isEmpty()) return folders
        return folders.map { folder ->
            if (folder.id == folderId) {
                folder.copy(repoIds = folder.repoIds.filterNot { repoIds.contains(it) })
            } else {
                folder
            }
        }
    }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context get() = getApplication()
    private val prefs = SecurePrefs(appContext)
    private val repo = NativeRepository(prefs)

    private fun initialUiStateFromFilters(): MainUiState {
        val f = prefs.loadTabFilters()
        val wasLegacyTrending = f.activeTab.equals("TRENDING", ignoreCase = true)
        val tab = if (wasLegacyTrending) {
            MainTab.DISCOVER
        } else {
            MainTab.entries.find { it.name == f.activeTab } ?: MainTab.DISCOVER
        }
        val mode = when {
            wasLegacyTrending -> "trending"
            f.discoverMode in listOf("apk", "global", "trending") -> f.discoverMode
            f.isApkScope -> "apk"
            else -> "global"
        }
        return MainUiState(
            activeTab = tab,
            discoverMode = mode,
            isApkScope = mode == "apk" || (mode == "global" && f.isApkScope),
            discoverCategory = f.discoverCategory,
            discoverSort = f.discoverSort,
            discoverPeriod = f.discoverPeriod,
            discoverMinStars = f.discoverMinStars,
            discoverLanguage = f.discoverLanguage,
            androidCategory = f.androidCategory,
            androidSort = f.androidSort,
            androidLanguage = f.androidLanguage,
            trendingScope = f.trendingScope,
            trendingPeriod = f.trendingPeriod,
            trendingLanguage = f.trendingLanguage,
            spotlightSort = f.spotlightSort,
            spotlightKeyword = f.spotlightKeyword,
            aiLabSection = f.aiLabSection,
            mcpFilter = f.mcpFilter,
            evalFilter = f.evalFilter,
            aiLabSort = f.aiLabSort,
            vaultSubTab = f.vaultSubTab,
            selectedFolderId = f.selectedFolderId,
        )
    }

    private fun persistTabFilters(st: MainUiState = _ui.value) {
        prefs.saveTabFilters(
            PersistedTabFilters(
                activeTab = st.activeTab.name,
                discoverMode = st.discoverMode,
                isApkScope = st.isApkScope,
                discoverCategory = st.discoverCategory,
                discoverSort = st.discoverSort,
                discoverPeriod = st.discoverPeriod,
                discoverMinStars = st.discoverMinStars,
                discoverLanguage = st.discoverLanguage,
                androidCategory = st.androidCategory,
                androidSort = st.androidSort,
                androidLanguage = st.androidLanguage,
                trendingScope = st.trendingScope,
                trendingPeriod = st.trendingPeriod,
                trendingLanguage = st.trendingLanguage,
                spotlightSort = st.spotlightSort,
                spotlightKeyword = st.spotlightKeyword,
                aiLabSection = st.aiLabSection,
                mcpFilter = st.mcpFilter,
                evalFilter = st.evalFilter,
                aiLabSort = st.aiLabSort,
                vaultSubTab = st.vaultSubTab,
                selectedFolderId = st.selectedFolderId,
            ),
        )
    }

    private val _ui = MutableStateFlow(initialUiStateFromFilters())
    val ui: StateFlow<MainUiState> = _ui.asStateFlow()

    private val crashGuardHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        val summary = buildString {
            append(throwable::class.java.simpleName)
            throwable.message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
            val topFrame = throwable.stackTrace.firstOrNull { it.className.startsWith("io.onegitvault") }
                ?: throwable.stackTrace.firstOrNull()
            if (topFrame != null) {
                append("\n\nAt ${topFrame.className}.${topFrame.methodName}(${topFrame.fileName}:${topFrame.lineNumber})")
            }
        }
        prefs.saveCrashReportSync(summary)
        showRuntimeWarning("Action Interrupted by Error", summary)
    }

    fun showRuntimeWarning(title: String, details: String) {
        _ui.update {
            it.copy(
                detailLoading = false,
                spotlightLoading = false,
                androidLoading = false,
                androidLoadingMore = false,
                discoverLoading = false,
                discoverLoadingMore = false,
                translatingReadme = false,
                runtimeWarningTitle = title,
                runtimeWarningBody = details.take(2_500),
            )
        }
    }

    fun dismissRuntimeWarning() {
        _ui.update { it.copy(runtimeWarningTitle = null, runtimeWarningBody = null) }
    }

    private var oauthPollJob: Job? = null
    private var discoverJob: Job? = null
    private var androidJob: Job? = null
    private var androidEnrichJob: Job? = null
    private var trendingJob: Job? = null
    private var spotlightJob: Job? = null
    private var aiLabJob: Job? = null
    private var detailJob: Job? = null
    private var translateJob: Job? = null
    private var downloadJob: Job? = null
    private var spotlightTranslateJob: Job? = null
    private var idlePrefetchJob: Job? = null
    private var lastRoomSyncMs: Long = 0L
    private val inFlightSummarySlugs = mutableSetOf<String>()
    private val summarySemaphore = Semaphore(2)

    private var discoverHydratedLive = false
    private var androidHydratedLive = false
    private var trendingHydratedLive = false
    private var spotlightHydratedLive = false
    private var mcpHydratedLive = false
    private var evalHydratedLive = false

    private fun <K, V> putBounded(map: Map<K, V>, key: K, value: V, maxSize: Int): Map<K, V> {
        if (map.size < maxSize || map.containsKey(key)) return map + (key to value)
        val out = LinkedHashMap<K, V>(maxSize)
        val drop = map.size - maxSize + 1
        var skipped = 0
        for ((k, v) in map) {
            if (skipped < drop) {
                skipped++
                continue
            }
            out[k] = v
        }
        out[key] = value
        return out
    }

    override fun onCleared() {
        super.onCleared()
        oauthPollJob?.cancel()
        discoverJob?.cancel()
        androidJob?.cancel()
        androidEnrichJob?.cancel()
        trendingJob?.cancel()
        spotlightJob?.cancel()
        aiLabJob?.cancel()
        detailJob?.cancel()
        translateJob?.cancel()
        downloadJob?.cancel()
        spotlightTranslateJob?.cancel()
        idlePrefetchJob?.cancel()
        inFlightSummarySlugs.clear()
    }

    init {
        bootstrap()
    }

    private fun bootstrap() {
        viewModelScope.launch(crashGuardHandler) {
            val priorCrashReport = prefs.consumeCrashReport()
            val savedBookmarks = prefs.loadBookmarks()
            val cacheBrainDir = java.io.File(appContext.filesDir, "cache_brain").apply { mkdirs() }.absolutePath
            val initialBrainStats = repo.initCacheBrain(cacheBrainDir, savedBookmarks.map { it.id })
            repo.warmRustApkCacheFromDisk()
            val savedHistory = prefs.loadHistory()
            val savedSearchHistory = prefs.loadSearchHistory()
            val savedFolders = prefs.loadFolders()
            val savedAnnotations = prefs.loadAnnotations()
            val savedRooms = prefs.loadSharedRooms()
            val savedInterests = prefs.loadInterests()
            val hasToken = prefs.getSecureToken().isNotEmpty()
            val cachedUser = prefs.getCachedUser()
            val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            val briefDismissed = prefs.getMorningBriefDismissedDate() == todayStr

            val meta = repo.getAppMeta()
            val curState = _ui.value
            val discoverKey = repo.discoverCacheKey(
                categoryId = curState.discoverCategory,
                searchQuery = curState.discoverSearchQuery,
                sort = curState.discoverSort,
                period = curState.discoverPeriod,
                minStars = curState.discoverMinStars,
                language = curState.discoverLanguage,
                isApkTab = curState.isApkScope,
                ignoreFilters = curState.discoverSearchQuery.isNotBlank(),
            )
            val trendingKey = repo.trendingCacheKey(curState.trendingScope, curState.trendingPeriod, curState.trendingLanguage)
            val spotlightKey = repo.discoverCacheKey(
                categoryId = "all",
                searchQuery = curState.spotlightKeyword.ifBlank { savedInterests.firstOrNull() ?: "android" },
                sort = curState.spotlightSort,
                period = if (curState.spotlightSort == "today") "today" else "all",
                minStars = 0L,
                language = "",
                isApkTab = curState.spotlightKeyword.ifBlank { savedInterests.firstOrNull() ?: "android" }.let {
                    it.contains("android", ignoreCase = true) || it.contains("apk", ignoreCase = true)
                },
                ignoreFilters = curState.spotlightKeyword.isNotBlank(),
            )
            val mcpKey = repo.aiLabCacheKey("mcp", curState.mcpFilter, curState.aiLabSearch, curState.aiLabSort)
            val evalKey = repo.aiLabCacheKey("eval", curState.evalFilter, curState.aiLabSearch, curState.aiLabSort)

            val instantDiscover = repo.peekCachedFeed(discoverKey)?.result?.repositories
                ?.takeIf { it.isNotEmpty() }
                ?: repo.getCuratedSnapshot(if (curState.isApkScope) "apks" else "global")
            val androidKey = repo.verifiedApkCacheKey(
                categoryId = curState.androidCategory,
                searchQuery = curState.androidSearchQuery,
                sort = curState.androidSort,
                language = curState.androidLanguage,
            )
            val instantAndroid = repo.peekCachedFeed(androidKey)?.result?.repositories
                ?.filter { ApkInstaller.filterCompatibleMobileApks(it.latestRelease?.assets.orEmpty()).isNotEmpty() }
                ?.takeIf { it.isNotEmpty() }
                ?: repo.queryLocalCorpus(
                    query = "",
                    apkOnly = true,
                    categoryId = curState.androidCategory,
                    language = curState.androidLanguage,
                    limit = 16,
                )
            val instantTrending = repo.peekCachedFeed(trendingKey)?.result?.repositories
                ?.takeIf { it.isNotEmpty() }
                ?: repo.getCuratedSnapshot(if (curState.trendingScope == "apk") "apks" else "global")
            val instantSpotlight = repo.peekCachedFeed(spotlightKey)?.result?.repositories
                ?.takeIf { it.isNotEmpty() }
                ?: instantDiscover
            val instantMcp = repo.peekCachedFeed(mcpKey)?.result?.repositories
                ?.takeIf { it.isNotEmpty() }
                ?: repo.getCuratedSnapshot("mcp")
            val instantEval = repo.peekCachedFeed(evalKey)?.result?.repositories
                ?.takeIf { it.isNotEmpty() }
                ?: repo.getCuratedSnapshot("eval")
            val habitSnap = repo.getHabitSnapshot()
            val firstMcpArt = repo.generateMcpArtifact(
                "database",
                "fastmcp",
                "niche-db-mcp",
                "stdio",
                "./data/analytics.duckdb",
            )
            val initialSuite = repo.generateSyntheticSuite(
                "rag",
                _ui.value.evalVectors,
                1000,
                42,
                "",
            )

            val firstRoom = savedRooms.firstOrNull()
            val firstMerged = if (firstRoom != null) repo.mergeSharedRoom(firstRoom) else emptyList()
            val validFolderId = savedFolders.find { it.id == curState.selectedFolderId }?.id

            _ui.update {
                it.copy(
                    themeMode = prefs.getThemeMode(),
                    dynamicColor = prefs.getDynamicColor(),
                    compactCards = prefs.getCompactCards(),
                    meta = meta,
                    discoverRepos = instantDiscover,
                    androidRepos = instantAndroid,
                    spotlightRepos = instantSpotlight,
                    trendingRepos = instantTrending,
                    mcpRepos = instantMcp,
                    evalRepos = instantEval,
                    mcpArtifact = firstMcpArt,
                    generatedSuite = initialSuite,
                    bookmarks = savedBookmarks,
                    viewHistory = savedHistory,
                    searchHistory = savedSearchHistory,
                    folders = savedFolders,
                    selectedFolderId = validFolderId,
                    annotations = savedAnnotations,
                    sharedRooms = savedRooms,
                    selectedRoomId = firstRoom?.id,
                    mergedRoomRepos = firstMerged,
                    interests = savedInterests,
                    isSignedIn = hasToken,
                    user = if (hasToken) cachedUser else null,
                    oauthClientId = prefs.getOAuthClientId(),
                    personalGistId = prefs.getPersonalGistId(),
                    habitSnapshot = habitSnap,
                    morningBriefDismissedToday = briefDismissed,
                    cacheBrainStats = initialBrainStats,
                    runtimeWarningTitle = if (priorCrashReport != null) "Recovered From Unexpected Error" else it.runtimeWarningTitle,
                    runtimeWarningBody = priorCrashReport ?: it.runtimeWarningBody,
                )
            }

            // Hydrate active visible tab immediately (silently via SWR if cards are already painted)
            when (_ui.value.activeTab) {
                MainTab.DISCOVER -> {
                    if (_ui.value.discoverMode == "trending") {
                        loadTrendingFeed(forceRefresh = false, silent = instantTrending.isNotEmpty())
                    } else {
                        loadDiscoverFeed(reset = true, forceRefresh = false, silent = instantDiscover.isNotEmpty())
                    }
                }
                MainTab.ANDROID_APPS -> {
                    loadAndroidAppsFeed(reset = true, forceRefresh = false, silent = instantAndroid.isNotEmpty())
                }
                MainTab.SPOTLIGHT -> {
                    loadSpotlightFeed(reset = true, forceRefresh = false, silent = instantSpotlight.isNotEmpty())
                }
                MainTab.AI_LAB -> {
                    val activeAiList = if (_ui.value.aiLabSection == "eval") instantEval else instantMcp
                    loadAiLabRepos(
                        kind = _ui.value.aiLabSection,
                        reset = true,
                        forceRefresh = false,
                        silent = activeAiList.isNotEmpty(),
                    )
                }
                MainTab.VAULT -> when (_ui.value.vaultSubTab) {
                    "starred" -> loadStarredRepos()
                    "watch" -> {
                        refreshReleaseRadar()
                        loadWatchedRepos()
                    }
                    "friends" -> autoSyncSelectedRoomIfStale()
                }
            }
            launch { checkUserStatus() }
            launch { refreshInstalledApps() }
            launch { runAppUpdateCheck(silent = true) }
            instantDiscover.firstOrNull()?.let { preloadSummary(it) }
            launchIdleTabPrefetch()
        }
    }

    private fun launchIdleTabPrefetch() {
        idlePrefetchJob?.cancel()
        idlePrefetchJob = viewModelScope.launch {
            delay(1100)
            val rl = _ui.value.rateLimit
            val lowSearchQuota = !rl.isAuthenticated && rl.searchRemaining in 1L..2L
            val plan = repo.getAdaptivePrefetchPlan()
            val tabSequence = plan.orderedTabs.ifEmpty {
                listOf("discover", "android_apps", "trending", "spotlight", "ai_lab_mcp", "ai_lab_eval")
            }
            for (target in tabSequence) {
                when (target) {
                    "discover" -> if (!lowSearchQuota && !discoverHydratedLive && _ui.value.discoverMode != "trending") {
                        loadDiscoverFeed(reset = true, forceRefresh = false, silent = true)
                        discoverJob?.join()
                        delay(250)
                    }
                    "android_apps" -> if (!lowSearchQuota && !androidHydratedLive) {
                        loadAndroidAppsFeed(reset = true, forceRefresh = false, silent = true)
                        androidJob?.join()
                        androidEnrichJob?.join()
                        delay(250)
                    }
                    "trending" -> if (!trendingHydratedLive) {
                        loadTrendingFeed(forceRefresh = false, silent = true)
                        trendingJob?.join()
                        delay(250)
                    }
                    "spotlight" -> if (!lowSearchQuota && !spotlightHydratedLive) {
                        loadSpotlightFeed(reset = true, forceRefresh = false, silent = true)
                        spotlightJob?.join()
                        _ui.value.spotlightRepos.take(2).forEach { preloadSummary(it) }
                        delay(250)
                    }
                    "ai_lab_mcp" -> if (!lowSearchQuota && !mcpHydratedLive) {
                        loadAiLabRepos(kind = "mcp", reset = true, forceRefresh = false, silent = true)
                        aiLabJob?.join()
                        delay(250)
                    }
                    "ai_lab_eval" -> if (!lowSearchQuota && !evalHydratedLive) {
                        loadAiLabRepos(kind = "eval", reset = true, forceRefresh = false, silent = true)
                        aiLabJob?.join()
                        delay(250)
                    }
                }
            }
            repo.flushCacheBrain()
            val refreshedStats = repo.getCacheBrainStats()
            _ui.update { it.copy(cacheBrainStats = refreshedStats) }
        }
    }

    fun consumeToast() {
        _ui.update { it.copy(toastMsg = null, streakMilestoneMsg = null) }
    }

    private fun showToast(msg: String) {
        _ui.update { it.copy(toastMsg = msg) }
    }

    fun selectTab(tab: MainTab) {
        if (_ui.value.activeTab != tab) {
            _ui.update { it.copy(activeTab = tab) }
            persistTabFilters()
        }
        val st = _ui.value
        when (tab) {
            MainTab.DISCOVER -> {
                if (st.discoverMode == "trending") {
                    if (!trendingHydratedLive) loadTrendingFeed(forceRefresh = false, silent = st.trendingRepos.isNotEmpty())
                } else if (!discoverHydratedLive) {
                    loadDiscoverFeed(reset = true, forceRefresh = false, silent = st.discoverRepos.isNotEmpty())
                }
            }
            MainTab.ANDROID_APPS -> if (!androidHydratedLive) {
                loadAndroidAppsFeed(reset = true, forceRefresh = false, silent = st.androidRepos.isNotEmpty())
            }
            MainTab.SPOTLIGHT -> if (!spotlightHydratedLive) {
                loadSpotlightFeed(reset = true, forceRefresh = false, silent = st.spotlightRepos.isNotEmpty())
            }
            MainTab.AI_LAB -> {
                val needHydrate = if (st.aiLabSection == "eval") !evalHydratedLive else !mcpHydratedLive
                val existingAi = if (st.aiLabSection == "eval") st.evalRepos else st.mcpRepos
                if (needHydrate) {
                    loadAiLabRepos(kind = st.aiLabSection, reset = true, forceRefresh = false, silent = existingAi.isNotEmpty())
                }
            }
            MainTab.VAULT -> {
                if (st.vaultSubTab == "starred" && st.starredRepos.isEmpty()) loadStarredRepos()
                if (st.vaultSubTab == "friends") autoSyncSelectedRoomIfStale()
            }
        }
    }

    fun handleDeepLink(targetTab: String?, targetRepo: String?, rawUri: String? = null) {
        val roomCode = VaultUtils.extractRoomCodeFromDeepLink(rawUri)
            ?: VaultUtils.extractRoomCodeFromDeepLink(targetRepo)
        if (!roomCode.isNullOrBlank()) {
            _ui.update { it.copy(activeTab = MainTab.VAULT, vaultSubTab = "friends") }
            joinFriendSharedRoom(roomCode)
            return
        }
        when (targetTab?.lowercase()) {
            "vault" -> _ui.update { it.copy(activeTab = MainTab.VAULT) }
            "recent", "history" -> _ui.update { it.copy(activeTab = MainTab.VAULT, vaultSubTab = "recent") }
            "trending" -> setDiscoverMode("trending")
            "android", "apps", "apks" -> _ui.update { it.copy(activeTab = MainTab.ANDROID_APPS) }
            "spotlight" -> _ui.update { it.copy(activeTab = MainTab.SPOTLIGHT) }
            "ai_lab", "ai-lab" -> _ui.update { it.copy(activeTab = MainTab.AI_LAB) }
            "discover" -> _ui.update { it.copy(activeTab = MainTab.DISCOVER) }
        }
        val slug = VaultUtils.extractGitHubRepoSlug(targetRepo) ?: targetRepo?.trim()
        if (!slug.isNullOrBlank()) {
            viewModelScope.launch {
                repo.fetchRepoBySlug(slug)
                    .onSuccess { openRepoDetail(it) }
                    .onFailure { showToast("Could not load repository: $slug") }
            }
        }
    }

    // ─── Discover Actions (Explore: Android, Global & Trending) ───
    fun setDiscoverMode(mode: String) {
        val normalized = when (mode) {
            "global", "all" -> "global"
            "trending" -> "trending"
            else -> "apk"
        }
        val isApk = normalized == "apk"
        val defaultCat = if (isApk) "android-apks" else "all"
        _ui.update {
            it.copy(
                activeTab = MainTab.DISCOVER,
                discoverMode = normalized,
                isApkScope = isApk,
                discoverCategory = if (normalized == "trending") it.discoverCategory else defaultCat,
                discoverSearchQuery = "",
                discoverPage = 1,
                discoverHasMore = true,
            )
        }
        persistTabFilters()
        if (normalized == "trending") {
            loadTrendingFeed(forceRefresh = false)
        } else {
            loadDiscoverFeed(reset = true)
        }
    }

    fun setDiscoverScope(isApk: Boolean) {
        setDiscoverMode(if (isApk) "apk" else "global")
    }

    fun setDiscoverCategory(categoryId: String) {
        _ui.update { it.copy(discoverCategory = categoryId, discoverPage = 1) }
        persistTabFilters()
        loadDiscoverFeed(reset = true)
    }

    fun setDiscoverSort(sort: String) {
        _ui.update { it.copy(discoverSort = sort, discoverPage = 1) }
        persistTabFilters()
        loadDiscoverFeed(reset = true)
    }

    fun setDiscoverPeriod(period: String) {
        _ui.update { it.copy(discoverPeriod = period, discoverPage = 1) }
        persistTabFilters()
        loadDiscoverFeed(reset = true)
    }

    fun setDiscoverMinStars(minStars: Long) {
        _ui.update { it.copy(discoverMinStars = minStars, discoverPage = 1) }
        persistTabFilters()
        loadDiscoverFeed(reset = true)
    }

    fun setDiscoverLanguage(language: String) {
        _ui.update { it.copy(discoverLanguage = language, discoverPage = 1) }
        persistTabFilters()
        loadDiscoverFeed(reset = true)
    }

    fun dismissMorningBrief() {
        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        prefs.setMorningBriefDismissedDate(todayStr)
        _ui.update { it.copy(morningBriefDismissedToday = true) }
    }

    fun removeSearchHistoryItem(query: String) {
        val clean = query.trim()
        val updated = _ui.value.searchHistory.filterNot { it.equals(clean, ignoreCase = true) }
        prefs.saveSearchHistory(updated)
        _ui.update { it.copy(searchHistory = updated) }
    }

    fun clearSearchHistory() {
        prefs.saveSearchHistory(emptyList())
        _ui.update { it.copy(searchHistory = emptyList()) }
        showToast("Cleared search history")
    }

    private fun recordSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        val updated = (listOf(clean) + _ui.value.searchHistory.filterNot { it.equals(clean, ignoreCase = true) }).take(12)
        prefs.saveSearchHistory(updated)
        _ui.update { it.copy(searchHistory = updated) }
    }

    fun setDiscoverSearch(query: String, navigateToDiscover: Boolean = true) {
        val clean = query.trim()
        val prevQuery = _ui.value.discoverSearchQuery
        if (clean.isNotEmpty()) recordSearchHistory(clean)
        _ui.update {
            if (clean.isNotEmpty()) {
                it.copy(
                    discoverSearchQuery = clean,
                    discoverMode = "global",
                    isApkScope = false,
                    discoverCategory = "all",
                    discoverPeriod = "all",
                    discoverSort = "stars",
                    discoverMinStars = 0L,
                    discoverLanguage = "",
                    discoverRepos = if (prevQuery == clean) it.discoverRepos else emptyList(),
                    discoverPage = 1,
                    discoverHasMore = false,
                    activeTab = MainTab.DISCOVER,
                )
            } else {
                it.copy(
                    discoverSearchQuery = "",
                    discoverPage = 1,
                    discoverHasMore = true,
                    activeTab = if (navigateToDiscover) MainTab.DISCOVER else it.activeTab,
                )
            }
        }
        persistTabFilters()
        if (clean.isNotEmpty() && !clean.startsWith("@")) {
            viewModelScope.launch {
                val localHits = repo.queryLocalCorpus(query = clean, apkOnly = false, limit = 25)
                if (localHits.isNotEmpty()) {
                    _ui.update { st ->
                        if (st.discoverSearchQuery == clean && st.discoverLoading) {
                            st.copy(discoverRepos = localHits)
                        } else st
                    }
                }
            }
        }
        loadDiscoverFeed(reset = true)
    }

    fun loadDiscoverFeed(reset: Boolean, forceRefresh: Boolean = false, silent: Boolean = false) {
        val cur = _ui.value
        val nextPage = if (reset) 1 else cur.discoverPage + 1
        if (!reset && (cur.discoverLoading || cur.discoverLoadingMore || !cur.discoverHasMore)) return

        if (reset) discoverJob?.cancel()
        discoverJob = viewModelScope.launch {
            _ui.update {
                when {
                    reset && (!silent || forceRefresh || it.discoverRepos.isEmpty()) -> it.copy(discoverLoading = true)
                    !reset -> it.copy(discoverLoadingMore = true)
                    else -> it
                }
            }
            val isGlobalSearch = cur.discoverSearchQuery.isNotBlank()
            val result = repo.fetchRepositories(
                categoryId = if (isGlobalSearch) "all" else cur.discoverCategory,
                searchQuery = cur.discoverSearchQuery,
                sort = if (isGlobalSearch) "best" else cur.discoverSort,
                page = nextPage,
                isApkTab = if (isGlobalSearch) false else cur.isApkScope,
                minStars = if (isGlobalSearch) 0L else cur.discoverMinStars,
                period = if (isGlobalSearch) "all" else cur.discoverPeriod,
                language = if (isGlobalSearch) "" else cur.discoverLanguage,
                ignoreFilters = isGlobalSearch,
                forceRefresh = forceRefresh,
            )
            discoverHydratedLive = true
            _ui.update { st ->
                val merged = if (reset) {
                    result.repositories
                } else {
                    (st.discoverRepos + result.repositories).distinctBy { it.id }
                }
                st.copy(
                    discoverRepos = merged,
                    discoverPage = nextPage,
                    discoverHasMore = result.hasMore,
                    discoverLoading = false,
                    discoverLoadingMore = false,
                    discoverIsCached = result.fromCache,
                )
            }
            if (reset && result.isRateLimit && (forceRefresh || isGlobalSearch)) {
                showToast("GitHub search rate limit reached — sign in or wait a few seconds")
            } else if (reset && forceRefresh) {
                when {
                    result.fromCache -> showToast("Offline/cached fallback shown — retry when connected")
                    else -> showToast("Refreshed ${result.repositories.size} repositories from GitHub")
                }
            }
        }
    }

    // ─── Trending Actions ───
    fun setTrendingFilter(scope: String = _ui.value.trendingScope, period: String = _ui.value.trendingPeriod, language: String = _ui.value.trendingLanguage) {
        _ui.update { it.copy(trendingScope = scope, trendingPeriod = period, trendingLanguage = language) }
        persistTabFilters()
        loadTrendingFeed(forceRefresh = false)
    }

    fun loadTrendingFeed(forceRefresh: Boolean = false, silent: Boolean = false) {
        val cur = _ui.value
        trendingJob?.cancel()
        trendingJob = viewModelScope.launch {
            if (!silent || forceRefresh || cur.trendingRepos.isEmpty()) {
                _ui.update { it.copy(trendingLoading = true) }
            }
            val result = repo.fetchTrending(cur.trendingScope, cur.trendingPeriod, cur.trendingLanguage, forceRefresh = forceRefresh)
            trendingHydratedLive = true
            _ui.update { it.copy(trendingRepos = result.repositories, trendingLoading = false) }
            TrendingWidgetProvider.notifyWidgetDataChanged(appContext)
        }
    }

    // ─── Dedicated Android APK Store Actions ───
    fun setAndroidCategory(categoryId: String) {
        _ui.update { it.copy(androidCategory = categoryId, androidPage = 1) }
        persistTabFilters()
        val cur = _ui.value
        val diskKey = repo.verifiedApkCacheKey(categoryId, cur.androidSearchQuery, cur.androidSort, cur.androidLanguage)
        val cachedFeed = repo.peekCachedFeed(diskKey)?.result?.repositories.orEmpty()
        viewModelScope.launch {
            val instantList = if (cachedFeed.isNotEmpty()) {
                cachedFeed
            } else {
                repo.queryLocalCorpus(
                    query = cur.androidSearchQuery,
                    apkOnly = true,
                    categoryId = categoryId,
                    language = cur.androidLanguage,
                    limit = 20,
                )
            }
            if (instantList.isNotEmpty() && _ui.value.androidCategory == categoryId) {
                _ui.update { it.copy(androidRepos = instantList) }
            }
            loadAndroidAppsFeed(reset = true, forceRefresh = false, silent = instantList.isNotEmpty())
        }
    }

    fun setAndroidSort(sort: String) {
        _ui.update { it.copy(androidSort = sort, androidPage = 1) }
        persistTabFilters()
        loadAndroidAppsFeed(reset = true)
    }

    fun setAndroidLanguage(language: String) {
        _ui.update { it.copy(androidLanguage = language, androidPage = 1) }
        persistTabFilters()
        loadAndroidAppsFeed(reset = true)
    }

    fun toggleAndroidOnlyReadyApks() {
        _ui.update { it.copy(androidOnlyReadyApks = !it.androidOnlyReadyApks) }
    }

    fun setAndroidSearch(query: String) {
        val clean = query.trim()
        val prevQuery = _ui.value.androidSearchQuery
        if (clean.isNotEmpty()) recordSearchHistory(clean)
        _ui.update {
            it.copy(
                androidSearchQuery = clean,
                androidRepos = if (clean.isNotEmpty() && prevQuery != clean) emptyList() else it.androidRepos,
                androidPage = 1,
                androidHasMore = false,
                androidLoadingMore = false,
                activeTab = MainTab.ANDROID_APPS,
            )
        }
        if (clean.isNotEmpty() && !clean.startsWith("@")) {
            viewModelScope.launch {
                val localApks = repo.queryLocalCorpus(query = clean, apkOnly = true, limit = 20)
                if (localApks.isNotEmpty()) {
                    _ui.update { st ->
                        if (st.androidSearchQuery == clean && st.androidLoading) {
                            st.copy(androidRepos = localApks)
                        } else st
                    }
                }
            }
        }
        loadAndroidAppsFeed(reset = true)
    }

    fun loadAndroidAppsFeed(reset: Boolean, forceRefresh: Boolean = false, silent: Boolean = false) {
        val cur = _ui.value
        val nextPage = if (reset) 1 else cur.androidPage + 1
        if (!reset && (cur.androidLoading || cur.androidLoadingMore || !cur.androidHasMore)) return

        if (reset) {
            androidJob?.cancel()
            androidEnrichJob?.cancel()
        }
        androidJob = viewModelScope.launch {
            _ui.update {
                when {
                    reset && (!silent || forceRefresh || it.androidRepos.isEmpty()) ->
                        it.copy(androidLoading = true, androidEnrichingApks = false)
                    !reset -> it.copy(androidLoadingMore = true, androidEnrichingApks = false)
                    else -> it
                }
            }
            val result = repo.fetchVerifiedApkApps(
                categoryId = cur.androidCategory,
                searchQuery = cur.androidSearchQuery,
                sort = cur.androidSort,
                language = cur.androidLanguage,
                page = nextPage,
                forceRefresh = forceRefresh,
                maxVerify = if (reset) 10 else 12,
            )
            androidHydratedLive = true
            val wave1Verified = result.repositories.mapNotNull { r ->
                val apks = ApkInstaller.filterCompatibleMobileApks(r.latestRelease?.assets.orEmpty())
                if (apks.isEmpty()) null else r.copy(hasApks = true, apkCount = apks.size)
            }
            val holdReplacementForWave2 =
                reset && silent && !forceRefresh &&
                result.pendingCandidates.isNotEmpty() &&
                cur.androidRepos.isNotEmpty() &&
                wave1Verified.size < cur.androidRepos.size

            if (!holdReplacementForWave2) {
                val merged = if (reset) {
                    wave1Verified
                } else {
                    (cur.androidRepos + wave1Verified).distinctBy { it.id }
                }
                _ui.update {
                    it.copy(
                        androidRepos = merged,
                        androidPage = nextPage,
                        androidHasMore = result.hasMore,
                        androidLoading = false,
                        androidLoadingMore = false,
                        androidEnrichingApks = false,
                    )
                }
            } else {
                _ui.update {
                    it.copy(
                        androidPage = nextPage,
                        androidHasMore = result.hasMore,
                        androidLoading = false,
                        androidLoadingMore = false,
                        androidEnrichingApks = false,
                    )
                }
            }

            if (result.pendingCandidates.isNotEmpty()) {
                val pending = result.pendingCandidates
                val snapCat = cur.androidCategory
                val snapQuery = cur.androidSearchQuery
                val snapSort = cur.androidSort
                val snapLang = cur.androidLanguage
                androidEnrichJob = viewModelScope.launch {
                    val releaseMap = repo.enrichAndroidApkReleases(pending.map { it.fullName })
                    val wave2Verified = pending.mapNotNull { cand ->
                        val rel = releaseMap[cand.fullName.lowercase()] ?: return@mapNotNull null
                        val apks = ApkInstaller.filterCompatibleMobileApks(rel.assets)
                        if (apks.isEmpty()) null
                        else cand.copy(hasApks = true, apkCount = apks.size, latestRelease = rel)
                    }
                    _ui.update { st ->
                        if (st.androidCategory != snapCat || st.androidSearchQuery != snapQuery ||
                            st.androidSort != snapSort || st.androidLanguage != snapLang
                        ) {
                            return@update st
                        }
                        val rawMerged = if (holdReplacementForWave2 || reset) {
                            (wave1Verified + wave2Verified).distinctBy { it.id }
                        } else {
                            (st.androidRepos + wave2Verified).distinctBy { it.id }
                        }
                        val base = if (rawMerged.isEmpty() && silent && !forceRefresh && st.androidRepos.isNotEmpty()) {
                            st.androidRepos
                        } else {
                            rawMerged
                        }
                        if (reset && wave2Verified.isNotEmpty()) {
                            repo.saveVerifiedApkFeedSnapshot(
                                categoryId = snapCat,
                                searchQuery = snapQuery,
                                sort = snapSort,
                                language = snapLang,
                                repositories = base,
                                totalCount = result.totalCount.coerceAtLeast(base.size.toLong()),
                                hasMore = result.hasMore,
                            )
                        }
                        st.copy(
                            androidRepos = base,
                            androidEnrichingApks = false,
                        )
                    }
                }
            }

            if (reset && forceRefresh) {
                when {
                    result.isRateLimit -> showToast("GitHub search limit reached — retry in a moment")
                    else -> showToast("Loaded ${wave1Verified.size} verified APK apps")
                }
            }
        }
    }

    // ─── Spotlight Actions ───
    fun selectSpotlightKeyword(query: String, sort: String = _ui.value.spotlightSort) {
        _ui.update { it.copy(spotlightKeyword = query, spotlightSort = sort, spotlightPage = 1) }
        persistTabFilters()
        loadSpotlightFeed(reset = true)
    }

    private val seenSpotlightIds = mutableSetOf<Long>()

    fun smartShuffleSpotlight() {
        val list = _ui.value.spotlightRepos.ifEmpty { return }
        viewModelScope.launch(Dispatchers.Default) {
            val seenIds = _ui.value.viewHistory.map { it.id }.toSet() + seenSpotlightIds
            val banditRanked = repo.rerankWithBandit(list, mode = "spotlight", seenIds = seenIds)
            _ui.update { it.copy(spotlightRepos = banditRanked, spotlightPage = 1) }
        }
    }

    fun setSpotlightSort(sort: String) {
        _ui.update { it.copy(spotlightSort = sort, spotlightPage = 1) }
        persistTabFilters()
        loadSpotlightFeed(reset = true)
    }

    fun loadSpotlightFeed(reset: Boolean, forceRefresh: Boolean = false, silent: Boolean = false) {
        val cur = _ui.value
        if (!reset && (cur.spotlightLoading)) return
        val nextPage = if (reset) 1 else cur.spotlightPage + 1
        if (reset) spotlightJob?.cancel()
        spotlightJob = viewModelScope.launch(crashGuardHandler) {
            if (!silent || forceRefresh || cur.spotlightRepos.isEmpty()) {
                _ui.update { it.copy(spotlightLoading = true) }
            }
            val query = cur.spotlightKeyword.ifBlank {
                cur.interests.firstOrNull() ?: "android"
            }
            val period = if (cur.spotlightSort == "today") "today" else "all"
            val result = repo.fetchRepositories(
                categoryId = "all",
                searchQuery = query,
                sort = cur.spotlightSort,
                page = nextPage,
                isApkTab = query.contains("android", ignoreCase = true) || query.contains("apk", ignoreCase = true),
                period = period,
                ignoreFilters = cur.spotlightKeyword.isNotBlank(),
                forceRefresh = forceRefresh,
            )
            spotlightHydratedLive = true
            val rawRepos = if (reset) {
                val seenIds = cur.viewHistory.map { it.id }.toSet() + seenSpotlightIds
                repo.rerankWithBandit(result.repositories, mode = "spotlight", seenIds = seenIds)
            } else {
                result.repositories
            }
            val appended = if (reset) rawRepos else (cur.spotlightRepos + rawRepos).distinctBy { it.id }
            _ui.update {
                it.copy(
                    spotlightRepos = if (reset) appended else appended.ifEmpty { cur.spotlightRepos },
                    spotlightPage = nextPage,
                    spotlightLoading = false,
                )
            }
        }
    }

    private var lastSpotlightSettledMs: Long = 0L
    private var lastSpotlightSettledRepo: Repository? = null

    fun onSpotlightPageVisible(index: Int) {
        val list = _ui.value.spotlightRepos
        if (index in list.indices) {
            val item = list[index]
            val nowMs = System.currentTimeMillis()
            val prevRepo = lastSpotlightSettledRepo
            if (prevRepo != null && prevRepo.id != item.id && (nowMs - lastSpotlightSettledMs) in 150L..1200L) {
                recordEngagement(prevRepo, "skip")
            }
            lastSpotlightSettledMs = nowMs
            lastSpotlightSettledRepo = item
            seenSpotlightIds.add(item.id)
            recordEngagement(item, "view")
            recordViewedRepo(item)
            preloadSummary(item)
            if (index + 1 in list.indices) preloadSummary(list[index + 1])
            if (index >= list.size - 3 && !_ui.value.spotlightLoading) {
                loadSpotlightFeed(reset = false)
            }
        }
    }

    private fun recordViewedRepo(repository: Repository) {
        val next = (listOf(repository) + _ui.value.viewHistory).distinctBy { it.id }.take(30)
        prefs.saveHistory(next)
        _ui.update { it.copy(viewHistory = next) }
    }

    fun clearViewHistory() {
        prefs.saveHistory(emptyList())
        _ui.update { it.copy(viewHistory = emptyList()) }
        showToast("Cleared recently viewed history")
    }

    private fun preloadSummary(repository: Repository) {
        val key = repository.fullName
        if (_ui.value.readmeSummaries.containsKey(key) || !inFlightSummarySlugs.add(key)) return
        viewModelScope.launch(crashGuardHandler) {
            try {
                val summary = summarySemaphore.withPermit {
                    loadSummaryForRepoIfNeeded(repository)
                }
                if (summary != null) {
                    _ui.update { st ->
                        st.copy(readmeSummaries = putBounded(st.readmeSummaries, key, summary, maxSize = 60))
                    }
                }
            } finally {
                inFlightSummarySlugs.remove(key)
            }
        }
    }

    private suspend fun loadSummaryForRepoIfNeeded(repository: Repository?): ReadmeSummary? {
        if (repository == null) return null
        return repo.fetchFastReadmeSummary(repository)
    }

    // ─── AI Lab Actions ───
    fun setAiLabSection(section: String) {
        _ui.update { it.copy(aiLabSection = section) }
        persistTabFilters()
        if (section == "eval" && !evalHydratedLive) {
            loadAiLabRepos(kind = "eval", reset = true)
        } else if (section == "mcp" && !mcpHydratedLive) {
            loadAiLabRepos(kind = "mcp", reset = true)
        }
    }

    fun setMcpSubTab(tab: String) {
        _ui.update { it.copy(mcpSubTab = tab) }
    }

    fun setEvalSubTab(tab: String) {
        _ui.update { it.copy(evalSubTab = tab) }
    }

    fun loadAiLabRepos(
        kind: String = _ui.value.aiLabSection,
        filter: String? = null,
        search: String? = null,
        sort: String? = null,
        reset: Boolean = true,
        forceRefresh: Boolean = false,
        silent: Boolean = false,
    ) {
        val cur = _ui.value
        val nextFilter = filter ?: if (kind == "mcp") cur.mcpFilter else cur.evalFilter
        val nextSearch = search ?: cur.aiLabSearch
        val nextSort = sort ?: cur.aiLabSort
        val curPage = if (kind == "mcp") cur.mcpPage else cur.evalPage
        val curHasMore = if (kind == "mcp") cur.mcpHasMore else cur.evalHasMore
        if (!reset && (cur.aiLabLoading || cur.aiLabLoadingMore || !curHasMore)) return

        val nextPage = if (reset) 1 else curPage + 1
        val existingRepos = if (kind == "mcp") cur.mcpRepos else cur.evalRepos
        _ui.update {
            val base = if (kind == "mcp") {
                it.copy(mcpFilter = nextFilter, aiLabSearch = nextSearch, aiLabSort = nextSort)
            } else {
                it.copy(evalFilter = nextFilter, aiLabSearch = nextSearch, aiLabSort = nextSort)
            }
            when {
                reset && (!silent || forceRefresh || existingRepos.isEmpty()) -> base.copy(aiLabLoading = true)
                !reset -> base.copy(aiLabLoadingMore = true)
                else -> base
            }
        }
        if (reset) persistTabFilters()
        if (reset) aiLabJob?.cancel()
        aiLabJob = viewModelScope.launch {
            val res = repo.fetchAiLabRepos(kind, nextFilter, nextSearch, nextSort, nextPage, forceRefresh = forceRefresh)
            if (kind == "mcp") mcpHydratedLive = true else evalHydratedLive = true
            _ui.update { st ->
                if (kind == "mcp") {
                    val merged = if (reset) res.repositories else (st.mcpRepos + res.repositories).distinctBy { it.id }
                    st.copy(
                        mcpRepos = merged,
                        mcpPage = nextPage,
                        mcpHasMore = res.hasMore,
                        aiLabLoading = false,
                        aiLabLoadingMore = false,
                    )
                } else {
                    val merged = if (reset) res.repositories else (st.evalRepos + res.repositories).distinctBy { it.id }
                    st.copy(
                        evalRepos = merged,
                        evalPage = nextPage,
                        evalHasMore = res.hasMore,
                        aiLabLoading = false,
                        aiLabLoadingMore = false,
                    )
                }
            }
        }
    }

    fun updateMcpBuilder(
        domainId: String = _ui.value.mcpDomainId,
        stack: String = _ui.value.mcpStack,
        serverName: String = _ui.value.mcpServerName,
        transport: String = _ui.value.mcpTransport,
        targetHint: String = _ui.value.mcpTargetHint,
    ) {
        val domainChanged = domainId != _ui.value.mcpDomainId
        val bp = _ui.value.meta.mcpBlueprints.find { it.id == domainId }
        val effectiveName = if (domainChanged && bp != null) bp.defaultServerName else serverName
        val effectiveTarget = if (domainChanged && bp != null) bp.defaultTargetHint else targetHint

        _ui.update {
            it.copy(
                mcpDomainId = domainId,
                mcpStack = stack,
                mcpServerName = effectiveName,
                mcpTransport = transport,
                mcpTargetHint = effectiveTarget,
            )
        }
        viewModelScope.launch {
            val art = repo.generateMcpArtifact(domainId, stack, effectiveName, transport, effectiveTarget)
            _ui.update { it.copy(mcpArtifact = art) }
        }
    }

    fun updateEvalConfig(
        domainId: String = _ui.value.evalDomainId,
        count: Int = _ui.value.evalCount,
        seed: Int = _ui.value.evalSeed,
        customContext: String = _ui.value.evalCustomContext,
        toggleVector: String? = null,
    ) {
        val nextVectors = if (toggleVector == null) {
            _ui.value.evalVectors
        } else {
            val cur = _ui.value.evalVectors.toMutableList()
            if (cur.contains(toggleVector) && cur.size > 1) cur.remove(toggleVector)
            else if (!cur.contains(toggleVector)) cur.add(toggleVector)
            cur
        }
        _ui.update {
            it.copy(
                evalDomainId = domainId,
                evalVectors = nextVectors,
                evalCount = count,
                evalSeed = seed,
                evalCustomContext = customContext,
            )
        }
        regenerateSyntheticSuite()
    }

    fun setEvalVectorPreviewFilter(filter: String) {
        _ui.update { it.copy(evalVectorPreviewFilter = filter) }
    }

    fun regenerateSyntheticSuite() {
        val cur = _ui.value
        viewModelScope.launch {
            val bundle = repo.generateSyntheticSuite(
                domain = cur.evalDomainId,
                vectors = cur.evalVectors,
                count = cur.evalCount,
                seed = cur.evalSeed,
                customContext = cur.evalCustomContext,
            )
            _ui.update { it.copy(generatedSuite = bundle) }
        }
    }

    fun exportSyntheticSuite(format: String) {
        val bundle = _ui.value.generatedSuite ?: return
        val domainLabel = _ui.value.meta.appDomains.find { it.id == _ui.value.evalDomainId }?.label ?: _ui.value.evalDomainId
        viewModelScope.launch {
            val text = repo.exportSyntheticSuite(format, domainLabel, bundle.cases)
            val ext = when (format) {
                "csv" -> "csv"
                "promptfoo" -> "yaml"
                else -> "jsonl"
            }
            val mime = if (format == "csv") "text/csv" else "text/plain"
            ShareHelper.shareGeneratedFile(appContext, "ogv-edge-cases-${_ui.value.evalDomainId}.$ext", text, mime)
        }
    }

    fun runEndpointStressTest(endpointUrl: String, apiKey: String, model: String) {
        val cases = _ui.value.generatedSuite?.cases.orEmpty()
        if (cases.isEmpty()) return
        _ui.update { it.copy(probeEndpointUrl = endpointUrl, probeApiKey = apiKey, probeModel = model, probeRunning = true) }
        viewModelScope.launch {
            repo.runEndpointStressTest(endpointUrl, apiKey, model, cases)
                .onSuccess { results -> _ui.update { it.copy(probeResults = results, probeRunning = false) } }
                .onFailure { err ->
                    _ui.update { it.copy(probeRunning = false) }
                    showToast(err.message ?: "Stress test failed")
                }
        }
    }

    // ─── Repo Detail Page, Translation & Annotations ───
    fun retryRepoDetail() {
        val cur = _ui.value.detailRepo ?: return
        openRepoDetailInternal(cur, forceRefresh = true)
    }

    fun openRepoDetail(repository: Repository) {
        openRepoDetailInternal(repository, forceRefresh = false)
    }

    private fun openRepoDetailInternal(repository: Repository, forceRefresh: Boolean) {
        detailJob?.cancel()
        translateJob?.cancel()
        _ui.update {
            it.copy(
                detailRepo = repository,
                detailBundle = null,
                detailLoading = true,
                detailIsOfflineSnapshot = false,
                showTranslatedReadme = false,
                translatingReadme = false,
            )
        }
        recordEngagement(repository, "detail_open")
        recordViewedRepo(repository)

        detailJob = viewModelScope.launch(crashGuardHandler) {
            try {
                val (recentCache, cachedOffline, isFreshCache) = withContext(Dispatchers.IO) {
                    val recent = if (!forceRefresh) runCatching { prefs.loadRecentDetailCache(repository.fullName) }.getOrNull() else null
                    val offline = runCatching { prefs.loadOfflineRepoBundle(repository.id) }.getOrNull() ?: recent?.bundle
                    val fresh = recent != null && prefs.isDetailCacheFresh(recent) && recent.bundle.readmeMarkdown.isNotBlank()
                    Triple(recent, offline, fresh)
                }
                if (cachedOffline != null || isFreshCache) {
                    _ui.update { st ->
                        if (st.detailRepo?.id != repository.id) st
                        else st.copy(
                            detailBundle = cachedOffline,
                            detailLoading = !isFreshCache,
                            detailIsOfflineSnapshot = cachedOffline != null && !isFreshCache,
                        )
                    }
                }
                if (isFreshCache) return@launch

                // Run blocking JNI call detached from withTimeoutOrNull so timeout wakes UI promptly at 10s
                val deferred = CompletableDeferred<Result<RepoDetailBundle>>()
                viewModelScope.launch(Dispatchers.IO + crashGuardHandler) {
                    val outcome = try {
                        repo.fetchRepoDetailBundle(repository, forceRefresh = forceRefresh)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                    deferred.complete(outcome)
                }
                val result = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                    deferred.await()
                }
                if (result != null) {
                    result.onSuccess { bundle ->
                        if (_ui.value.bookmarks.any { it.id == bundle.repo.id }) {
                            runCatching { prefs.saveOfflineRepoBundle(bundle) }
                        }
                        _ui.update { st ->
                            if (st.detailRepo?.id != repository.id) st
                            else st.copy(
                                detailRepo = bundle.repo,
                                detailBundle = bundle,
                                detailLoading = false,
                                detailIsOfflineSnapshot = false,
                                readmeSummaries = putBounded(st.readmeSummaries, bundle.repo.fullName, bundle.summary, maxSize = 60),
                            )
                        }
                    }.onFailure { err ->
                        showToast("Couldn't load full README: ${err.message?.take(60) ?: "network error"}")
                        _ui.update { st ->
                            if (st.detailRepo?.id != repository.id) st
                            else {
                                val fallbackReleases = listOfNotNull(repository.latestRelease)
                                val fallbackApks = repository.latestRelease?.assets?.filter { a -> a.isApk }.orEmpty()
                                val fallback = st.detailBundle ?: RepoDetailBundle(
                                    repo = repository,
                                    readmeMarkdown = repository.description.orEmpty(),
                                    summary = ReadmeSummary(headline = repository.description ?: "Repository overview"),
                                    releases = fallbackReleases,
                                    apkAssets = fallbackApks,
                                )
                                st.copy(detailBundle = fallback, detailLoading = false)
                            }
                        }
                    }
                } else {
                    _ui.update { st ->
                        if (st.detailRepo?.id != repository.id) st
                        else {
                            val fallbackReleases = listOfNotNull(repository.latestRelease)
                            val fallbackApks = repository.latestRelease?.assets?.filter { a -> a.isApk }.orEmpty()
                            val fallback = st.detailBundle ?: RepoDetailBundle(
                                repo = repository,
                                readmeMarkdown = repository.description.orEmpty(),
                                summary = ReadmeSummary(headline = repository.description ?: "Repository overview"),
                                releases = fallbackReleases,
                                apkAssets = fallbackApks,
                            )
                            st.copy(detailBundle = fallback, detailLoading = false)
                        }
                    }
                }
            } finally {
                _ui.update { st ->
                    if (st.detailRepo?.id == repository.id && st.detailLoading) {
                        st.copy(detailLoading = false)
                    } else st
                }
            }
        }
    }

    fun closeRepoDetail() {
        detailJob?.cancel()
        translateJob?.cancel()
        _ui.update {
            it.copy(
                detailRepo = null,
                detailBundle = null,
                detailLoading = false,
                detailIsOfflineSnapshot = false,
                showTranslatedReadme = false,
                translatingReadme = false,
            )
        }
    }

    fun toggleTranslateReadme() {
        val cur = _ui.value
        val activeRepo = cur.detailRepo ?: return
        if (cur.showTranslatedReadme) {
            _ui.update { it.copy(showTranslatedReadme = false) }
            return
        }
        if (cur.translatedReadmes.containsKey(activeRepo.fullName)) {
            _ui.update { it.copy(showTranslatedReadme = true) }
            return
        }
        val rawMd = cur.detailBundle?.readmeMarkdown.orEmpty().ifBlank { activeRepo.description.orEmpty() }
        if (rawMd.isBlank() || cur.translatingReadme) return
        translateJob?.cancel()
        translateJob = viewModelScope.launch {
            _ui.update { it.copy(translatingReadme = true) }
            val result = runCatching { repo.translateMarkdown(rawMd) }.getOrNull()
            val translated = result?.first.orEmpty()
            val didTranslate = result?.second == true && translated.isNotBlank()
            if (didTranslate) {
                recordEngagement(activeRepo, "translate")
                _ui.update { st ->
                    st.copy(
                        translatedReadmes = putBounded(st.translatedReadmes, activeRepo.fullName, translated, maxSize = 20),
                        showTranslatedReadme = st.detailRepo?.id == activeRepo.id,
                        translatingReadme = false,
                    )
                }
                showToast("Translated README to English")
            } else {
                _ui.update { it.copy(translatingReadme = false) }
                showToast(if (result == null) "Translation unavailable right now" else "README is already in English")
            }
        }
    }

    fun saveRepoAnnotation(repository: Repository, note: String, tags: List<String>) {
        val key = repository.id.toString()
        val map = _ui.value.annotations.toMutableMap()
        val existing = map[key] ?: VaultAnnotation()
        map[key] = existing.copy(note = note.trim(), tags = tags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct())
        prefs.saveAnnotations(map)
        _ui.update { it.copy(annotations = map) }
    }

    fun toggleBookmark(repository: Repository) {
        val current = _ui.value.bookmarks
        val exists = current.any { it.id == repository.id }
        val nextBookmarks: List<Repository>
        val nextFolders: List<VaultFolder>
        if (exists) {
            val (cleanedBookmarks, cleanedFolders) = VaultBatchOps.removeBookmarks(
                bookmarks = current,
                folders = _ui.value.folders,
                repoIds = setOf(repository.id),
            )
            nextBookmarks = cleanedBookmarks
            nextFolders = cleanedFolders
            prefs.removeOfflineRepoBundle(repository.id)
            showToast("Removed ${repository.name} from Vault")
        } else {
            nextBookmarks = listOf(repository) + current
            nextFolders = _ui.value.folders
            _ui.value.detailBundle?.let { bundle ->
                if (bundle.repo.id == repository.id) prefs.saveOfflineRepoBundle(bundle)
            }
            recordEngagement(repository, "save")
            showToast("Saved ${repository.name} to Vault")
        }
        persistBookmarksAndFolders(nextBookmarks, nextFolders)
    }

    fun removeBookmarksBatch(repoIds: Set<Long>) {
        if (repoIds.isEmpty()) return
        val cur = _ui.value
        val removedCount = cur.bookmarks.count { repoIds.contains(it.id) }
        if (removedCount == 0) return
        repoIds.forEach { prefs.removeOfflineRepoBundle(it) }
        val (nextBookmarks, nextFolders) = VaultBatchOps.removeBookmarks(cur.bookmarks, cur.folders, repoIds)
        persistBookmarksAndFolders(nextBookmarks, nextFolders)
        showToast("Removed $removedCount ${if (removedCount == 1) "repo" else "repos"} from Vault")
    }

    private fun persistBookmarksAndFolders(nextBookmarks: List<Repository>, nextFolders: List<VaultFolder>) {
        prefs.saveBookmarks(nextBookmarks)
        prefs.saveFolders(nextFolders)
        _ui.update { it.copy(bookmarks = nextBookmarks, folders = nextFolders) }
        prefs.saveVaultWidgetRepo(nextBookmarks.firstOrNull())
        VaultReleaseWidgetProvider.notifyWidgetDataChanged(appContext)

        if (_ui.value.isSignedIn) {
            viewModelScope.launch {
                repo.syncBookmarksToCloud(nextBookmarks, _ui.value.interests, nextFolders, _ui.value.annotations)
                    .onSuccess { gid ->
                        if (gid.isNotBlank()) _ui.update { it.copy(personalGistId = gid) }
                    }
            }
        }
    }

    fun toggleStar(repository: Repository) {
        if (!_ui.value.isSignedIn) {
            _ui.update { it.copy(showAuthDialog = true) }
            showToast("Connect GitHub in Settings to star repositories")
            return
        }
        val currentlyStarred = _ui.value.detailBundle?.viewerHasStarred == true ||
            _ui.value.starredRepos.any { it.id == repository.id }
        val nextState = !currentlyStarred
        viewModelScope.launch {
            repo.toggleStar(repository.fullName, nextState)
                .onSuccess { ok ->
                    if (ok) {
                        val updatedStarred = if (nextState) {
                            (listOf(repository) + _ui.value.starredRepos).distinctBy { it.id }
                        } else {
                            _ui.value.starredRepos.filterNot { it.id == repository.id }
                        }
                        _ui.update { st ->
                            st.copy(
                                starredRepos = updatedStarred,
                                detailBundle = st.detailBundle?.copy(viewerHasStarred = nextState),
                            )
                        }
                        if (nextState) recordEngagement(repository, "star")
                        showToast(if (nextState) "Starred ${repository.name} on GitHub" else "Removed star")
                    }
                }
                .onFailure { showToast(it.message ?: "Star update failed") }
        }
    }

    fun toggleWatchReleases(repository: Repository) {
        val key = repository.id.toString()
        val map = _ui.value.annotations.toMutableMap()
        val existing = map[key] ?: VaultAnnotation()
        val currentlyWatching = existing.watchReleases ||
            _ui.value.detailBundle?.viewerIsWatching == true ||
            _ui.value.watchedRepos.any { it.id == repository.id }
        val nextWatch = !currentlyWatching

        map[key] = existing.copy(watchReleases = nextWatch)
        prefs.saveAnnotations(map)
        if (nextWatch && _ui.value.bookmarks.none { it.id == repository.id }) {
            toggleBookmark(repository)
        }
        _ui.update { st ->
            val updatedWatched = if (nextWatch) {
                (listOf(repository) + st.watchedRepos).distinctBy { it.id }
            } else {
                st.watchedRepos.filterNot { it.id == repository.id }
            }
            st.copy(
                annotations = map,
                watchedRepos = updatedWatched,
                detailBundle = st.detailBundle?.let { b ->
                    if (b.repo.id == repository.id) b.copy(viewerIsWatching = nextWatch) else b
                },
            )
        }
        if (_ui.value.isSignedIn) {
    viewModelScope.launch {
                repo.toggleWatch(repository.fullName, nextWatch)
            }
        }
        showToast(if (nextWatch) "Watching ${repository.name} releases" else "Stopped watching ${repository.name}")
    }

    // ─── Vault Folders & Radar ───
    fun setVaultSubTab(tab: String) {
        _ui.update { it.copy(vaultSubTab = tab) }
        persistTabFilters()
        when (tab) {
            "starred" -> loadStarredRepos()
            "watch" -> {
                refreshReleaseRadar()
                loadWatchedRepos()
            }
            "friends" -> autoSyncSelectedRoomIfStale()
        }
    }

    fun loadStarredRepos() {
        if (!_ui.value.isSignedIn) return
        viewModelScope.launch {
            _ui.update { it.copy(starredLoading = true) }
            repo.fetchStarredRepos()
                .onSuccess { list -> _ui.update { it.copy(starredRepos = list, starredLoading = false) } }
                .onFailure { _ui.update { it.copy(starredLoading = false) } }
        }
    }

    fun loadWatchedRepos() {
        if (!_ui.value.isSignedIn) return
        viewModelScope.launch {
            _ui.update { it.copy(watchedLoading = true) }
            repo.fetchWatchedRepos()
                .onSuccess { list -> _ui.update { it.copy(watchedRepos = list, watchedLoading = false) } }
                .onFailure { _ui.update { it.copy(watchedLoading = false) } }
        }
    }

    fun createVaultFolder(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val folder = VaultFolder(id = "f_${UUID.randomUUID().toString().take(8)}", name = clean)
        val next = _ui.value.folders + folder
        prefs.saveFolders(next)
        _ui.update { it.copy(folders = next) }
    }

    fun assignRepoToFolder(repoId: Long, folderId: String) {
        val next = _ui.value.folders.map { f ->
            if (f.id == folderId) {
                val ids = if (f.repoIds.contains(repoId)) f.repoIds - repoId else f.repoIds + repoId
                f.copy(repoIds = ids)
            } else f
        }
        prefs.saveFolders(next)
        _ui.update { it.copy(folders = next) }
    }

    fun moveReposToFolderBatch(
        repoIds: Set<Long>,
        targetFolderId: String,
        sourceFolderId: String? = null,
    ) {
        if (repoIds.isEmpty()) return
        val cur = _ui.value
        val targetFolder = cur.folders.find { it.id == targetFolderId } ?: return
        val next = VaultBatchOps.moveToFolder(
            folders = cur.folders,
            repoIds = repoIds,
            targetFolderId = targetFolderId,
            sourceFolderId = sourceFolderId,
        )
        prefs.saveFolders(next)
        _ui.update { it.copy(folders = next) }
        val count = repoIds.size
        showToast("Moved $count ${if (count == 1) "repo" else "repos"} to ${targetFolder.name}")
    }

    fun createFolderAndMoveRepos(
        folderName: String,
        repoIds: Set<Long>,
        sourceFolderId: String? = null,
    ) {
        val clean = folderName.trim()
        if (clean.isEmpty() || repoIds.isEmpty()) return
        val existing = _ui.value.folders.find { it.name.equals(clean, ignoreCase = true) }
        if (existing != null) {
            moveReposToFolderBatch(repoIds, existing.id, sourceFolderId)
            return
        }
        val newFolder = VaultFolder(
            id = "f_${UUID.randomUUID().toString().take(8)}",
            name = clean,
        )
        val next = VaultBatchOps.moveToFolder(
            folders = _ui.value.folders + newFolder,
            repoIds = repoIds,
            targetFolderId = newFolder.id,
            sourceFolderId = sourceFolderId,
        )
        prefs.saveFolders(next)
        _ui.update { it.copy(folders = next) }
        val count = repoIds.size
        showToast("Moved $count ${if (count == 1) "repo" else "repos"} to $clean")
    }

    fun removeReposFromFolderBatch(repoIds: Set<Long>, folderId: String) {
        if (repoIds.isEmpty()) return
        val cur = _ui.value
        val folder = cur.folders.find { it.id == folderId } ?: return
        val next = VaultBatchOps.removeFromFolder(cur.folders, repoIds, folderId)
        prefs.saveFolders(next)
        _ui.update { it.copy(folders = next) }
        val count = repoIds.size
        showToast("Removed $count ${if (count == 1) "repo" else "repos"} from ${folder.name}")
    }

    fun selectFolderFilter(folderId: String?) {
        _ui.update { it.copy(selectedFolderId = folderId, desktopQueueFilter = false) }
        persistTabFilters()
    }

    fun setDesktopQueueFilter(enabled: Boolean) {
        _ui.update { it.copy(desktopQueueFilter = enabled, selectedFolderId = if (enabled) null else it.selectedFolderId) }
    }

    fun toggleDesktopQueue(repository: Repository) {
        val key = repository.id.toString()
        val map = _ui.value.annotations.toMutableMap()
        val existing = map[key] ?: VaultAnnotation()
        val nextQueued = !existing.inDesktopQueue
        map[key] = existing.copy(inDesktopQueue = nextQueued)
        prefs.saveAnnotations(map)
        var nextBookmarks = _ui.value.bookmarks
        if (nextQueued && nextBookmarks.none { it.id == repository.id }) {
            nextBookmarks = listOf(repository) + nextBookmarks
            prefs.saveBookmarks(nextBookmarks)
        }
        _ui.update { it.copy(annotations = map, bookmarks = nextBookmarks) }
        if (_ui.value.isSignedIn) {
            viewModelScope.launch {
                repo.syncBookmarksToCloud(nextBookmarks, _ui.value.interests, _ui.value.folders, map)
            }
        }
        showToast(if (nextQueued) "Queued ${repository.name} for Laptop" else "Removed ${repository.name} from Laptop Queue")
    }

    fun addBatchToDesktopQueue(repoIds: Set<Long>) {
        if (repoIds.isEmpty()) return
        val map = _ui.value.annotations.toMutableMap()
        repoIds.forEach { id ->
            val key = id.toString()
            val cur = map[key] ?: VaultAnnotation()
            map[key] = cur.copy(inDesktopQueue = true)
        }
        prefs.saveAnnotations(map)
        _ui.update { it.copy(annotations = map) }
        showToast("Added ${repoIds.size} repo(s) to Laptop Queue")
    }

    fun clearDesktopQueue() {
        val map = _ui.value.annotations.mapValues { (_, ann) ->
            if (ann.inDesktopQueue) ann.copy(inDesktopQueue = false) else ann
        }
        prefs.saveAnnotations(map)
        _ui.update { it.copy(annotations = map, desktopQueueFilter = false) }
        showToast("Cleared Laptop Queue")
    }

    fun clearPublishedAwesomeUrl() {
        _ui.update { it.copy(publishedAwesomeUrl = null) }
    }

    fun publishAwesomeListGist(title: String, subtitle: String, repos: List<Repository>) {
        if (repos.isEmpty()) return
        val markdown = VaultUtils.buildAwesomeListMarkdown(title, subtitle, repos, _ui.value.annotations)
        val slugTitle = title.trim().lowercase(java.util.Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "stack" }
        val filename = "awesome-$slugTitle.md"
        viewModelScope.launch {
            _ui.update { it.copy(publishingAwesome = true, publishedAwesomeUrl = null) }
            repo.publishPublicGist(
                filename = filename,
                description = "Awesome ${title.trim()} — curated via OneGitVault (${repos.size} repos)",
                content = markdown,
            )
                .onSuccess { res ->
                    _ui.update { it.copy(publishingAwesome = false, publishedAwesomeUrl = res.htmlUrl) }
                    showToast("Published Public Awesome-List Gist!")
                }
                .onFailure { err ->
                    _ui.update { it.copy(publishingAwesome = false) }
                    showToast(err.message ?: "Failed to publish public Gist")
                }
        }
    }

    fun scanInstalledAppsForGitHubRepos(deepGitHub: Boolean = false) {
        viewModelScope.launch {
            _ui.update { it.copy(appDiscoverScanning = true) }
            val apps = withContext(Dispatchers.IO) { ApkInstaller.listInstalledLaunchableApps(appContext) }
            val candidates = apps.filter { !it.isSystemApp }
            val cur = _ui.value
            val curatedApks = repo.getCuratedSnapshot("apks")
            val pool = (cur.bookmarks + cur.discoverRepos + cur.trendingRepos + curatedApks).distinctBy { it.id }
            val knownMatchedRepos = HashMap<String, Repository>()

            if (deepGitHub) {
                val toQuery = candidates
                    .filter { app ->
                        val slugKnown = VaultUtils.knownGitHubSlugForPackage(app.packageName)
                        val alreadyInPool = pool.any { r ->
                            (slugKnown != null && r.fullName.equals(slugKnown, true)) ||
                                cur.annotations[r.id.toString()]?.installedPackage == app.packageName
                        }
                        !alreadyInPool && (slugKnown != null || app.isSideloaded)
                    }
                    .take(8)
                for (app in toQuery) {
                    val slugKnown = VaultUtils.knownGitHubSlugForPackage(app.packageName)
                    val fetched = repo.findRepoForInstalledApp(app.packageName, app.appLabel, slugKnown)
                    if (fetched != null) {
                        knownMatchedRepos[app.packageName] = fetched
                    }
                }
            }

            val matches = candidates.mapNotNull { app ->
                val slugKnown = VaultUtils.knownGitHubSlugForPackage(app.packageName)
                val trackedRepo = cur.bookmarks.find { b ->
                    cur.annotations[b.id.toString()]?.installedPackage == app.packageName ||
                        (slugKnown != null && b.fullName.equals(slugKnown, true))
                }
                val matchedRepo = trackedRepo
                    ?: knownMatchedRepos[app.packageName]
                    ?: pool.find { r -> slugKnown != null && r.fullName.equals(slugKnown, true) }
                    ?: pool.find { r ->
                        ApkInstaller.findBestMatchingInstalledApp(r, listOf(app)) != null
                    }
                if (matchedRepo != null || app.isSideloaded || slugKnown != null) {
                    val alreadyTracked = trackedRepo != null &&
                        cur.annotations[trackedRepo.id.toString()]?.watchReleases == true
                    InstalledAppRepoMatch(app = app, repo = matchedRepo, isAlreadyTracked = alreadyTracked)
                } else null
            }.sortedWith(
                compareByDescending<InstalledAppRepoMatch> { it.repo != null && !it.isAlreadyTracked }
                    .thenByDescending { it.app.isSideloaded }
                    .thenByDescending { it.repo != null }
                    .thenBy { it.app.appLabel.lowercase(java.util.Locale.ROOT) },
            )

            _ui.update {
                it.copy(
                    installedApps = apps,
                    appDiscoverMatches = matches,
                    appDiscoverScanning = false,
                )
            }
        }
    }

    fun trackDiscoveredAppsBatch(picks: List<InstalledAppRepoMatch>) {
        val valid = picks.mapNotNull { m -> m.repo?.let { m.app to it } }
        if (valid.isEmpty()) return
        val nextBookmarks = (_ui.value.bookmarks + valid.map { it.second }).distinctBy { it.id }
        val nextAnnotations = _ui.value.annotations.toMutableMap()
        valid.forEach { (app, repoItem) ->
            val key = repoItem.id.toString()
            val prev = nextAnnotations[key] ?: VaultAnnotation()
            nextAnnotations[key] = prev.copy(
                watchReleases = true,
                installedPackage = app.packageName,
                installedVersion = app.versionName.ifBlank { prev.installedVersion },
            )
        }
        prefs.saveAnnotations(nextAnnotations)
        _ui.update { it.copy(annotations = nextAnnotations) }
        persistBookmarksAndFolders(nextBookmarks, _ui.value.folders)
        refreshReleaseRadar()
        showToast("Tracking ${valid.size} app(s) on Release Radar")
    }

    fun onApkSecurityAuditReady(file: java.io.File, audit: ApkSecurityAudit) {
        _ui.update { it.copy(pendingApkInstall = file to audit) }
    }

    fun confirmPendingApkInstall(hostContext: android.content.Context = appContext) {
        val pair = _ui.value.pendingApkInstall ?: return
        if (!ApkInstaller.canInstallPackages(hostContext)) {
            ApkInstaller.openUnknownAppsPermissionSettings(hostContext)
            showToast("Allow 'Install unknown apps' in Settings, then return to install.")
            return
        }
        val launched = ApkInstaller.promptInstallApk(hostContext, pair.first)
        if (launched.isSuccess) {
            _ui.update { it.copy(pendingApkInstall = null) }
        } else {
            val errMsg = launched.exceptionOrNull()?.message ?: "Could not launch package installer."
            showToast(errMsg)
        }
    }

    fun onInstallPermissionSettingsReturned(hostContext: android.content.Context) {
        if (_ui.value.pendingApkInstall == null) return
        if (ApkInstaller.canInstallPackages(hostContext)) {
            confirmPendingApkInstall(hostContext)
        } else {
            showToast("Permission not granted yet — enable 'Allow from this source' for OneGitVault.")
        }
    }

    fun dismissPendingApkInstall(deleteFile: Boolean = false) {
        val pair = _ui.value.pendingApkInstall ?: return
        if (deleteFile) {
            runCatching { pair.first.delete() }
            showToast("Deleted unverified APK")
        }
        _ui.update { it.copy(pendingApkInstall = null) }
    }

    fun setVaultSearchQuery(query: String) {
        _ui.update { it.copy(vaultSearchQuery = query) }
    }

    fun renameVaultFolder(folderId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val next = VaultUtils.renameFolder(_ui.value.folders, folderId, clean)
        prefs.saveFolders(next)
        _ui.update { it.copy(folders = next) }
        showToast("Renamed folder to $clean")
    }

    fun deleteVaultFolder(folderId: String) {
        val targetName = _ui.value.folders.find { it.id == folderId }?.name ?: return
        val next = VaultUtils.deleteFolder(_ui.value.folders, folderId)
        prefs.saveFolders(next)
        _ui.update {
            it.copy(
                folders = next,
                selectedFolderId = if (it.selectedFolderId == folderId) null else it.selectedFolderId,
            )
        }
        persistTabFilters()
        showToast("Deleted folder $targetName")
    }

    fun linkInstalledPackage(repository: Repository, packageName: String, installedVersion: String = "") {
        val cleanPkg = packageName.trim()
        val key = repository.id.toString()
        val map = _ui.value.annotations.toMutableMap()
        val existing = map[key] ?: VaultAnnotation()
        val detectedVer = if (installedVersion.isNotBlank()) installedVersion.trim()
        else if (cleanPkg.isNotEmpty()) ApkInstaller.getInstalledAppVersion(appContext, cleanPkg).orEmpty()
        else ""
        map[key] = existing.copy(
            installedPackage = cleanPkg.ifBlank { null },
            installedVersion = detectedVer.ifBlank { null },
        )
        prefs.saveAnnotations(map)
        _ui.update { it.copy(annotations = map) }
        if (cleanPkg.isNotBlank()) showToast("Linked $cleanPkg to ${repository.name}")
        else showToast("Unlinked app tracker for ${repository.name}")
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) { ApkInstaller.listInstalledLaunchableApps(appContext) }
            val byPkg = apps.associateBy { it.packageName }
            val map = _ui.value.annotations.toMutableMap()
            var changed = false
            map.forEach { (id, ann) ->
                val pkg = ann.installedPackage ?: return@forEach
                val liveVer = byPkg[pkg]?.versionName?.takeIf { it.isNotBlank() }
                if (liveVer != null && liveVer != ann.installedVersion) {
                    map[id] = ann.copy(installedVersion = liveVer)
                    changed = true
                }
            }
            if (changed) prefs.saveAnnotations(map)
            _ui.update { it.copy(installedApps = apps, annotations = if (changed) map else it.annotations) }
        }
    }

    fun toggleMcpStackRepo(repository: Repository) {
        _ui.update { cur ->
            val exists = cur.selectedMcpConfigRepos.any { it.id == repository.id }
            val next = if (exists) {
                cur.selectedMcpConfigRepos.filterNot { it.id == repository.id }
            } else {
                (cur.selectedMcpConfigRepos + repository).take(8)
            }
            cur.copy(selectedMcpConfigRepos = next)
        }
    }

    fun clearMcpStackRepos() {
        _ui.update { it.copy(selectedMcpConfigRepos = emptyList()) }
    }

    fun buildBackupJson(): String {
        val cur = _ui.value
        val now = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.format(java.util.Date())
        return prefs.encodeBackupBundle(
            VaultBackupBundle(
                version = 1,
                exportedAt = now,
                bookmarks = cur.bookmarks,
                folders = cur.folders,
                annotations = cur.annotations,
                interests = cur.interests,
                history = cur.viewHistory,
            ),
        )
    }

    fun buildMarkdownExport(): String {
        val cur = _ui.value
        return VaultUtils.exportVaultAsMarkdown(cur.bookmarks, cur.folders, cur.annotations)
    }

    fun importBackupJson(rawJson: String) {
        val bundle = prefs.decodeBackupBundle(rawJson)
        if (bundle == null) {
            showToast("Invalid backup file format")
            return
        }
        val cur = _ui.value
        val (mergedBookmarks, mergedFolders, mergedAnnotations) = VaultUtils.mergeBackupBundle(
            cur.bookmarks,
            cur.folders,
            cur.annotations,
            bundle,
        )
        val mergedHistory = (cur.viewHistory + bundle.history).distinctBy { it.id }.take(30)
        val mergedInterests = if (bundle.interests.isNotEmpty()) bundle.interests.distinct() else cur.interests

        prefs.saveBookmarks(mergedBookmarks)
        prefs.saveFolders(mergedFolders)
        prefs.saveAnnotations(mergedAnnotations)
        prefs.saveHistory(mergedHistory)
        prefs.saveInterests(mergedInterests)
        prefs.saveVaultWidgetRepo(mergedBookmarks.firstOrNull())
        VaultReleaseWidgetProvider.notifyWidgetDataChanged(appContext)

        _ui.update {
            it.copy(
                bookmarks = mergedBookmarks,
                folders = mergedFolders,
                annotations = mergedAnnotations,
                viewHistory = mergedHistory,
                interests = mergedInterests,
            )
        }
        showToast("Restored ${bundle.bookmarks.size} bookmarks & ${bundle.folders.size} folders")
    }

    fun pushVaultToGist() {
        val cur = _ui.value
        if (!cur.isSignedIn) {
            _ui.update { it.copy(showAuthDialog = true) }
            showToast("Sign in to GitHub (with 'gist' scope) to push Vault Gist")
            return
        }
        if (cur.gistSyncing) return
        viewModelScope.launch {
            _ui.update { it.copy(gistSyncing = true) }
            repo.syncBookmarksToCloud(cur.bookmarks, cur.interests, cur.folders, cur.annotations)
                .onSuccess { gid ->
                    _ui.update {
                        it.copy(
                            gistSyncing = false,
                            personalGistId = gid.ifBlank { it.personalGistId },
                        )
                    }
                    showToast("Pushed ${cur.bookmarks.size} Vault bookmarks to secret GitHub Gist")
                }
                .onFailure { err ->
                    _ui.update { it.copy(gistSyncing = false) }
                    showToast(err.message ?: "Could not push Vault Gist (verify 'gist' scope)")
                }
        }
    }

    fun pullVaultFromGist() {
        val cur = _ui.value
        if (!cur.isSignedIn) {
            _ui.update { it.copy(showAuthDialog = true) }
            showToast("Sign in to GitHub to pull Vault Gist")
            return
        }
        if (cur.gistSyncing) return
        viewModelScope.launch {
            _ui.update { it.copy(gistSyncing = true) }
            repo.pullBookmarksFromCloud()
                .onSuccess { found ->
                    if (found == null) {
                        _ui.update { it.copy(gistSyncing = false) }
                        showToast("No OneGitVault Gist found yet — tap Push as Gist first")
                        return@onSuccess
                    }
                    val payload = found.payload
                    val (mergedBookmarks, mergedFolders, mergedAnnotations) = VaultUtils.mergeBackupBundle(
                        _ui.value.bookmarks,
                        _ui.value.folders,
                        _ui.value.annotations,
                        VaultBackupBundle(
                            bookmarks = payload.bookmarks,
                            folders = payload.folders,
                            annotations = payload.annotations,
                            interests = payload.interests,
                        ),
                    )
                    val mergedInterests = if (payload.interests.isNotEmpty()) payload.interests.distinct() else _ui.value.interests
                    prefs.saveBookmarks(mergedBookmarks)
                    prefs.saveFolders(mergedFolders)
                    prefs.saveAnnotations(mergedAnnotations)
                    prefs.saveInterests(mergedInterests)
                    prefs.saveVaultWidgetRepo(mergedBookmarks.firstOrNull())
                    VaultReleaseWidgetProvider.notifyWidgetDataChanged(appContext)
                    _ui.update {
                        it.copy(
                            bookmarks = mergedBookmarks,
                            folders = mergedFolders,
                            annotations = mergedAnnotations,
                            interests = mergedInterests,
                            personalGistId = found.gistId.ifBlank { it.personalGistId },
                            gistSyncing = false,
                        )
                    }
                    showToast("Pulled ${payload.bookmarks.size} bookmarks from GitHub Gist")
                }
                .onFailure { err ->
                    _ui.update { it.copy(gistSyncing = false) }
                    showToast(err.message ?: "Could not pull Vault Gist")
                }
        }
    }

    fun refreshReleaseRadar() {
        val watched = _ui.value.bookmarks.filter { _ui.value.annotations[it.id.toString()]?.watchReleases == true }
            .ifEmpty { _ui.value.bookmarks.take(10) }
        if (watched.isEmpty()) return
        viewModelScope.launch {
            _ui.update { it.copy(radarChecking = true) }
            val latest = repo.checkLatestReleasesBatch(watched.map { it.fullName })
            _ui.update { it.copy(radarTags = latest, radarChecking = false) }
        }
    }

    // ─── Collaborative Friend Watch Rooms ───
    fun selectSharedRoom(roomId: String) {
        val room = _ui.value.sharedRooms.find { it.id == roomId } ?: return
        viewModelScope.launch {
            val merged = repo.mergeSharedRoom(room)
            _ui.update { it.copy(selectedRoomId = roomId, mergedRoomRepos = merged) }
            if (room.myGistId != null || room.friendGistId != null || room.partners.isNotEmpty()) {
                syncActiveSharedRoom(silent = true)
            }
        }
    }

    private fun autoSyncSelectedRoomIfStale() {
        val now = System.currentTimeMillis()
        if (now - lastRoomSyncMs < 20_000L) return
        val cur = _ui.value
        val active = cur.sharedRooms.find { it.id == cur.selectedRoomId } ?: cur.sharedRooms.firstOrNull()
        if (active != null && (active.myGistId != null || active.friendGistId != null || active.partners.isNotEmpty())) {
            syncActiveSharedRoom(silent = true)
        } else if (cur.isSignedIn && cur.sharedRooms.isEmpty()) {
            discoverSharedRoomsFromGists(silent = true)
        }
    }

    fun createSharedRoom(roomName: String, roomPin: String = "", publicPin: Boolean = true) {
        val cleanName = roomName.trim().ifEmpty { "Dev Stack Watch" }
        val cleanPin = roomPin.trim().trimStart('#').filter { it.isDigit() }.takeIf { it.length in 4..10 }
        val room = SharedVaultRoom(
            id = "room_${UUID.randomUUID().toString().take(8)}",
            roomName = cleanName,
            myLabel = _ui.value.user?.login ?: "You",
            createdAt = "",
            roomPin = cleanPin,
            publicPin = publicPin,
        )
        viewModelScope.launch {
            _ui.update { it.copy(sharedRoomLoading = true) }
            val res = repo.pushSharedRoom(room)
            saveAndSelectRoom(res.room, res.message)
        }
    }

    fun joinFriendSharedRoom(codeInput: String) {
        viewModelScope.launch {
            _ui.update { it.copy(sharedRoomLoading = true) }
            val res = repo.joinFriendSharedRoom(codeInput)
            if (res.room.id.isNotBlank()) {
                saveAndSelectRoom(res.room, res.message)
            } else {
                _ui.update { it.copy(sharedRoomLoading = false, sharedRoomStatus = res.message) }
            }
        }
    }

    fun pairFriendCodeToCurrentRoom(friendCode: String) {
        val curRoom = _ui.value.sharedRooms.find { it.id == _ui.value.selectedRoomId } ?: return
        viewModelScope.launch {
            _ui.update { it.copy(sharedRoomLoading = true) }
            val normalizedInput = VaultUtils.extractRoomCodeFromDeepLink(friendCode) ?: friendCode
            val tokenJson = RustJson.codec.encodeToString(prefs.getSecureToken())
            val inputJson = RustJson.codec.encodeToString(normalizedInput)
            val resolvedRes = RustJson.call<Map<String, String?>>(
                "shared_room_resolve_code",
                """{"input":$inputJson,"token":$tokenJson}""",
            )
            val gid = resolvedRes.getOrNull()?.get("gist_id")
            if (gid.isNullOrBlank()) {
                val errMsg = resolvedRes.exceptionOrNull()?.message
                    ?: "Could not resolve PIN or room code. Try 482915, @friend#482915, or room token."
                _ui.update { it.copy(sharedRoomLoading = false, sharedRoomStatus = errMsg) }
                return@launch
            }
            val basePartners = curRoom.partners.toMutableList()
            if (curRoom.friendGistId != null && basePartners.none { it.gistId == curRoom.friendGistId }) {
                basePartners.add(
                    SharedRoomPartner(
                        gistId = curRoom.friendGistId,
                        label = curRoom.friendLabel,
                        items = curRoom.friendItems,
                        lastSyncedAt = curRoom.lastSyncedAt,
                    ),
                )
            }
            if (basePartners.none { it.gistId == gid }) {
                basePartners.add(SharedRoomPartner(gistId = gid, label = "Friend"))
            }
            val updated = curRoom.copy(
                friendGistId = curRoom.friendGistId ?: gid,
                partners = basePartners.take(6),
            )
            val res = repo.syncSharedRoom(updated)
            saveAndSelectRoom(res.room, res.message)
        }
    }

    fun removePartnerFromActiveRoom(partnerGistId: String) {
        val curRoom = _ui.value.sharedRooms.find { it.id == _ui.value.selectedRoomId } ?: return
        val remaining = curRoom.partners.filterNot { it.gistId == partnerGistId }
        val nextFirst = remaining.firstOrNull()
        val updated = curRoom.copy(
            partners = remaining,
            friendGistId = if (curRoom.friendGistId == partnerGistId) nextFirst?.gistId else curRoom.friendGistId,
            friendLabel = if (curRoom.friendGistId == partnerGistId) (nextFirst?.label ?: "Friend") else curRoom.friendLabel,
            friendItems = if (curRoom.friendGistId == partnerGistId) (nextFirst?.items ?: emptyList()) else curRoom.friendItems,
        )
        viewModelScope.launch {
            saveAndSelectRoom(updated, "Removed member from room")
        }
    }

    fun syncActiveSharedRoom(silent: Boolean = false) {
        val curRoom = _ui.value.sharedRooms.find { it.id == _ui.value.selectedRoomId } ?: return
        lastRoomSyncMs = System.currentTimeMillis()
        viewModelScope.launch {
            if (!silent) _ui.update { it.copy(sharedRoomLoading = true) }
            val res = repo.syncSharedRoom(curRoom)
            val status = res.warning ?: res.message
            saveAndSelectRoom(res.room, if (silent && res.room == curRoom && _ui.value.sharedRoomStatus.isNotEmpty()) _ui.value.sharedRoomStatus else status)
        }
    }

    fun discoverSharedRoomsFromGists(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _ui.update { it.copy(sharedRoomLoading = true) }
            repo.discoverSharedRooms()
                .onSuccess { discovered ->
                    if (discovered.isEmpty()) {
                        if (!silent) {
                            _ui.update { it.copy(sharedRoomLoading = false, sharedRoomStatus = "No prior Shared Room Gists found on this GitHub account.") }
                        } else {
                            _ui.update { it.copy(sharedRoomLoading = false) }
                        }
                    } else {
                        val mergedList = (discovered + _ui.value.sharedRooms).distinctBy { it.id }
                        prefs.saveSharedRooms(mergedList)
                        val first = mergedList.first()
                        val mergedItems = repo.mergeSharedRoom(first)
                        _ui.update {
                            it.copy(
                                sharedRooms = mergedList,
                                selectedRoomId = first.id,
                                mergedRoomRepos = mergedItems,
                                sharedRoomLoading = false,
                                sharedRoomStatus = "Loaded ${discovered.size} room(s) from your Secret Gists.",
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _ui.update {
                        it.copy(
                            sharedRoomLoading = false,
                            sharedRoomStatus = if (silent) it.sharedRoomStatus else (err.message ?: "Discover failed"),
                        )
                    }
                }
        }
    }

    fun addRepoSlugToActiveRoom(slugInput: String, note: String = "") {
        val curRoom = _ui.value.sharedRooms.find { it.id == _ui.value.selectedRoomId } ?: return
        viewModelScope.launch {
            _ui.update { it.copy(sharedRoomLoading = true) }
            repo.fetchRepoBySlug(slugInput)
                .onSuccess { foundRepo ->
                    addRepoToSharedRoom(foundRepo, curRoom.id, note)
                }
                .onFailure { err ->
                    _ui.update { it.copy(sharedRoomLoading = false, sharedRoomStatus = err.message ?: "Repo lookup failed") }
                }
        }
    }

    fun addRepoToSharedRoom(
        repository: Repository,
        roomId: String? = null,
        note: String = "",
        reaction: String? = null,
    ) {
        addBatchToSharedRoom(listOf(repository), roomId, note, reaction)
    }

    fun addBatchToSharedRoom(
        repositories: List<Repository>,
        roomId: String? = null,
        note: String = "",
        reaction: String? = null,
    ) {
        if (repositories.isEmpty()) return
        viewModelScope.launch {
            var rooms = _ui.value.sharedRooms.toMutableList()
            val targetRoom = rooms.find { it.id == (roomId ?: _ui.value.selectedRoomId) }
                ?: SharedVaultRoom(
                    id = "room_${UUID.randomUUID().toString().take(8)}",
                    roomName = "Friends Co-Watch Room",
                    myLabel = _ui.value.user?.login ?: "You",
                ).also { rooms.add(0, it) }

            val nowStamp = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).format(java.util.Date())
            val ownerHandle = _ui.value.user?.login ?: "You"
            val newItems = repositories.map { repository ->
                recordEngagement(repository, "cowatch")
                SharedRoomRepoItem(
                    repo = repository,
                    addedBy = ownerHandle,
                    addedAt = nowStamp,
                    note = note.trim().ifEmpty { null },
                    reaction = reaction?.trim()?.ifEmpty { null },
                )
            }
            val nextItems = (newItems + targetRoom.myItems).distinctBy { it.repo.fullName.lowercase() }
            val updatedRoom = targetRoom.copy(myItems = nextItems)

            _ui.update { it.copy(coWatchTargetRepo = null, sharedRoomLoading = true) }
            val res = repo.pushSharedRoom(updatedRoom)
            val labelSummary = if (repositories.size == 1) repositories.first().name else "${repositories.size} repos"
            val statusMsg = if (res.ok) {
                "Added $labelSummary & synced with room friends!"
            } else {
                "Added $labelSummary locally — ${res.warning ?: res.message}"
            }
            saveAndSelectRoom(res.room, statusMsg)
            showToast(if (res.ok) "Synced $labelSummary to ${res.room.roomName}" else statusMsg)
        }
    }

    fun saveAllRoomReposToVault() {
        val roomRepos = _ui.value.mergedRoomRepos.map { it.repo }
        if (roomRepos.isEmpty()) return
        val before = _ui.value.bookmarks.size
        val next = (roomRepos + _ui.value.bookmarks).distinctBy { it.id }
        val added = next.size - before
        persistBookmarksAndFolders(next, _ui.value.folders)
        showToast(if (added > 0) "Saved $added new repo(s) to Vault" else "All room repos already in Vault")
    }

    fun removeRepoFromActiveRoom(fullName: String) {
        val curRoom = _ui.value.sharedRooms.find { it.id == _ui.value.selectedRoomId } ?: return
        val updated = curRoom.copy(myItems = curRoom.myItems.filterNot { it.repo.fullName.equals(fullName, ignoreCase = true) })
        viewModelScope.launch {
            _ui.update { it.copy(sharedRoomLoading = true) }
            val res = repo.pushSharedRoom(updated)
            val msg = if (res.ok) "Removed $fullName & synced room" else "Removed locally (${res.warning ?: res.message})"
            saveAndSelectRoom(res.room, msg)
        }
    }

    fun deleteRoomLocal(roomId: String) {
        val next = _ui.value.sharedRooms.filterNot { it.id == roomId }
        prefs.saveSharedRooms(next)
        viewModelScope.launch {
            val first = next.firstOrNull()
            val merged = if (first != null) repo.mergeSharedRoom(first) else emptyList()
            _ui.update { it.copy(sharedRooms = next, selectedRoomId = first?.id, mergedRoomRepos = merged) }
        }
    }

    private suspend fun saveAndSelectRoom(room: SharedVaultRoom, statusMsg: String) {
        val nextList = _ui.value.sharedRooms.toMutableList()
        val idx = nextList.indexOfFirst { it.id == room.id }
        if (idx >= 0) nextList[idx] = room else nextList.add(0, room)
        prefs.saveSharedRooms(nextList)
        val merged = repo.mergeSharedRoom(room)
        _ui.update {
            it.copy(
                sharedRooms = nextList,
                selectedRoomId = room.id,
                mergedRoomRepos = merged,
                sharedRoomLoading = false,
                sharedRoomStatus = statusMsg,
            )
        }
    }

    // ─── Habit & Modals ───
    private fun recordEngagement(repository: Repository, kind: String) {
        viewModelScope.launch(crashGuardHandler) {
            val cur = _ui.value
            val tabKey = when (cur.activeTab) {
                MainTab.DISCOVER -> if (cur.discoverMode == "trending") "trending" else "discover"
                MainTab.ANDROID_APPS -> "android_apps"
                MainTab.SPOTLIGHT -> "spotlight"
                MainTab.AI_LAB -> if (cur.aiLabSection == "eval") "ai_lab_eval" else "ai_lab_mcp"
                MainTab.VAULT -> "discover"
            }
            val catKey = when (cur.activeTab) {
                MainTab.ANDROID_APPS -> cur.androidCategory
                MainTab.DISCOVER -> cur.discoverCategory
                else -> "all"
            }
            val stats = repo.recordTasteSignal(repository, kind, tabKey, catKey)
            if (kind == "skip") {
                _ui.update { it.copy(cacheBrainStats = stats) }
                return@launch
            }
            val res = repo.recordRepoEngagement(repository, kind)
            _ui.update { st ->
                st.copy(
                    habitSnapshot = res.snapshot,
                    cacheBrainStats = stats,
                    streakMilestoneMsg = if (res.completedJustNow) "Daily 5 Complete! ${res.snapshot.streakDays}-Day Streak!" else st.streakMilestoneMsg,
                )
            }
        }
    }

    fun openCoWatchPicker(repository: Repository) {
        _ui.update { it.copy(coWatchTargetRepo = repository) }
    }
    fun dismissCoWatchPicker() {
        _ui.update { it.copy(coWatchTargetRepo = null) }
    }

    fun setSettingsDialog(open: Boolean) {
        _ui.update { it.copy(showSettingsDialog = open) }
        if (open) {
            viewModelScope.launch {
                val liveStats = repo.getCacheBrainStats()
                _ui.update { it.copy(cacheBrainStats = liveStats) }
            }
        }
    }
    fun setDevDnaDialog(open: Boolean) = _ui.update { it.copy(showDevDnaDialog = open) }
    fun setAuthDialog(open: Boolean) = _ui.update { it.copy(showAuthDialog = open, authStatusMsg = "") }
    fun setInterestsDialog(open: Boolean) = _ui.update { it.copy(showInterestsDialog = open) }

    fun saveInterests(selected: List<String>) {
        val clean = selected.ifEmpty { listOf("android", "ai", "rust") }
        prefs.saveInterests(clean)
        _ui.update { it.copy(interests = clean, showInterestsDialog = false) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.setThemeMode(mode)
        _ui.update { it.copy(themeMode = mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.setDynamicColor(enabled)
        _ui.update { it.copy(dynamicColor = enabled) }
    }

    fun setCompactCards(compact: Boolean) {
        prefs.setCompactCards(compact)
        _ui.update { it.copy(compactCards = compact) }
    }

    // ─── GitHub Auth (PAT & Device Flow) & Self-Update ───
    fun saveManualToken(rawToken: String) {
        val clean = rawToken.trim().replace(Regex("^(Bearer|token)\\s+", RegexOption.IGNORE_CASE), "")
        if (clean.isEmpty()) {
            _ui.update { it.copy(authStatusMsg = "Please enter a valid GitHub Personal Access Token.") }
            return
        }
        prefs.saveSecureToken(clean)
        _ui.update { it.copy(isSignedIn = true, showAuthDialog = false, authStatusMsg = "") }
        viewModelScope.launch {
            checkUserStatus()
            showToast("Connected to GitHub via Encrypted Keystore!")
        }
    }

    fun signOutGitHub() {
        oauthPollJob?.cancel()
        prefs.saveSecureToken("")
        prefs.saveCachedUser(null)
        prefs.setPersonalGistId("")
        _ui.update {
            it.copy(
                isSignedIn = false,
                user = null,
                starredRepos = emptyList(),
                personalGistId = "",
                deviceSession = null,
                authStatusMsg = "",
            )
        }
        viewModelScope.launch { checkUserStatus() }
        showToast("Signed out from GitHub")
    }

    fun startOAuthDeviceFlow(clientId: String) {
        viewModelScope.launch {
            _ui.update { it.copy(authStatusMsg = "Requesting device code from GitHub...") }
            repo.startOAuthDeviceFlow(clientId)
                .onSuccess { session ->
                    _ui.update {
                        it.copy(
                            oauthClientId = clientId.trim(),
                            deviceSession = session,
                            authStatusMsg = "Copy code ${session.userCode} and authorize in browser.",
                        )
                    }
                    beginOAuthPolling(clientId.trim(), session)
                }
                .onFailure { err ->
                    _ui.update { it.copy(authStatusMsg = err.message ?: "Could not start Device Flow.") }
                }
        }
    }

    private fun beginOAuthPolling(clientId: String, session: DeviceCodeSession) {
        oauthPollJob?.cancel()
        oauthPollJob = viewModelScope.launch {
            var intervalSec = session.interval.coerceAtLeast(5)
            val deadlineMs = System.currentTimeMillis() + session.expiresIn * 1000L
            while (System.currentTimeMillis() < deadlineMs) {
                delay(intervalSec * 1000L)
                val poll = repo.pollOAuthDeviceFlow(clientId, session.deviceCode, intervalSec).getOrNull() ?: continue
                when (poll.status) {
                    "authorized" -> {
                        val tok = poll.accessToken.orEmpty()
                        if (tok.isNotEmpty()) {
                            prefs.saveSecureToken(tok)
                            _ui.update { it.copy(isSignedIn = true, deviceSession = null, showAuthDialog = false, authStatusMsg = "") }
                            checkUserStatus()
                            showToast("GitHub OAuth Device Flow signed in!")
                        }
                        return@launch
                    }
                    "slow_down" -> intervalSec = poll.nextIntervalSec.coerceAtLeast(intervalSec + 5)
                    "expired", "denied", "error" -> {
                        _ui.update { it.copy(deviceSession = null, authStatusMsg = poll.message ?: "Authorization stopped.") }
                        return@launch
                    }
                }
            }
        }
    }

    fun checkUserStatus(showFeedback: Boolean = false) {
        viewModelScope.launch {
            val res = repo.fetchUserAndLimits()
            _ui.update {
                it.copy(
                    user = res.user ?: it.user,
                    rateLimit = res.rateLimit,
                    isSignedIn = res.rateLimit.isAuthenticated,
                )
            }
            if (showFeedback) {
                showToast("GitHub quota synced: ${res.rateLimit.coreRemaining}/${res.rateLimit.coreLimit} REST · ${res.rateLimit.searchRemaining}/${res.rateLimit.searchLimit} Search")
            }
        }
    }

    fun checkAppUpdates() = runAppUpdateCheck(silent = false)

    private fun runAppUpdateCheck(silent: Boolean) {
        viewModelScope.launch {
            _ui.update { it.copy(checkingUpdate = true) }
            val currentVer = io.onegitvault.app.BuildConfig.VERSION_NAME
            repo.checkAppUpdate(currentVer)
                .onSuccess { info ->
                    _ui.update { it.copy(updateInfo = info, checkingUpdate = false) }
                    if (!silent && !info.hasUpdate) showToast("OneGitVault v$currentVer is up to date!")
                }
                .onFailure { err ->
                    _ui.update { it.copy(checkingUpdate = false) }
                    if (!silent) showToast(err.message ?: "Update check failed")
                }
        }
    }

    fun setUpdateDialog(open: Boolean) {
        _ui.update { it.copy(showUpdateDialog = open) }
    }

    fun cancelApkDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _ui.update { it.copy(apkDownloadState = null) }
        showToast("APK download cancelled")
    }

    fun downloadApkWithProgress(asset: ReleaseAsset, repoForTracking: Repository? = null) {
        if (!ApkInstaller.isTrustedDownloadUrl(asset.browserDownloadUrl)) {
            showToast("Blocked untrusted download host.")
            return
        }
        val compat = ApkInstaller.detectMobileAsset(asset.name, asset.contentType)
        if (!compat.isCompatible) {
            val reason = if (compat.abiLabel != null) {
                "Incompatible ABI (${compat.abiLabel}) for this device."
            } else {
                "Download disabled: only mobile-compatible Android APKs are supported."
            }
            showToast(reason)
            return
        }
        downloadJob?.cancel()
        val cleanName = ApkInstaller.sanitizeApkFilename(asset.name)
        _ui.update {
            it.copy(
                apkDownloadState = ApkDownloadState(
                    filename = cleanName,
                    downloadedBytes = 0L,
                    totalBytes = asset.size.takeIf { s -> s > 0L } ?: -1L,
                    statusText = "Connecting to GitHub...",
                    isActive = true,
                ),
            )
        }
        downloadJob = viewModelScope.launch {
            val result = ApkInstaller.downloadApkDirect(
                context = appContext,
                downloadUrl = asset.browserDownloadUrl,
                filename = asset.name,
                expectedSha256 = asset.digest,
                onProgress = { dlBytes, totalBytes, status ->
                    _ui.update { st ->
                        st.copy(
                            apkDownloadState = ApkDownloadState(
                                filename = cleanName,
                                downloadedBytes = dlBytes,
                                totalBytes = if (totalBytes > 0L) totalBytes else (asset.size.takeIf { s -> s > 0L } ?: -1L),
                                statusText = status,
                                isActive = true,
                            ),
                        )
                    }
                },
            )
            _ui.update { it.copy(apkDownloadState = null) }
            result.onSuccess { done ->
                repoForTracking?.let { recordEngagement(it, "apk_download") }
                done.archiveInfo?.let { info ->
                    repoForTracking?.let { linkInstalledPackage(it, info.packageName, info.versionName) }
                }
                if (done.savedToSystemDownloads) {
                    showToast("Saved $cleanName to Downloads")
                }
                onApkSecurityAuditReady(done.file, done.audit)
            }.onFailure { err ->
                if (err !is kotlinx.coroutines.CancellationException) {
                    showToast(err.message ?: "APK download failed")
                }
            }
        }
    }

    fun installSelfUpdateApk(info: AppUpdateInfo) {
        val url = info.apkDownloadUrl ?: return
        val name = info.apkName ?: "OneGitVault-${info.latestVersion}.apk"
        _ui.update { it.copy(showUpdateDialog = false) }
        downloadApkWithProgress(
            asset = ReleaseAsset(
                name = name,
                size = info.apkSize ?: 0L,
                browserDownloadUrl = url,
                contentType = "application/vnd.android.package-archive",
                isApk = true,
                digest = info.apkDigest,
            ),
            repoForTracking = null,
        )
    }

    fun toggleSpotlightCardTranslate(repository: Repository) {
        val cur = _ui.value
        val repoId = repository.id
        if (cur.spotlightTranslatedIds.contains(repoId)) {
            _ui.update { it.copy(spotlightTranslatedIds = it.spotlightTranslatedIds - repoId) }
            return
        }
        if (cur.translatedSpotlightSummaries.containsKey(repoId)) {
            _ui.update { it.copy(spotlightTranslatedIds = it.spotlightTranslatedIds + repoId) }
            return
        }
        spotlightTranslateJob?.cancel()
        spotlightTranslateJob = viewModelScope.launch {
            _ui.update { it.copy(translatingSpotlightId = repoId) }
            val baseSummary = _ui.value.readmeSummaries[repository.fullName]
                ?: loadSummaryForRepoIfNeeded(repository)?.also { sum ->
                    _ui.update { st ->
                        st.copy(readmeSummaries = putBounded(st.readmeSummaries, repository.fullName, sum, maxSize = 60))
                    }
                }
            val headlineSrc = baseSummary?.headline?.ifBlank { repository.description.orEmpty() }
                ?: repository.description.orEmpty().ifBlank { repository.name }
            val hlList = baseSummary?.highlights?.take(3).orEmpty()
            val inputs = listOf(headlineSrc) + hlList
            val (translatedList, didTranslate) = repo.translateBatch(inputs)
            if (didTranslate && translatedList.isNotEmpty()) {
                val trSummary = ReadmeSummary(
                    headline = translatedList.firstOrNull()?.ifBlank { headlineSrc } ?: headlineSrc,
                    highlights = translatedList.drop(1),
                    heroMediaUrl = baseSummary?.heroMediaUrl,
                )
                _ui.update { st ->
                    st.copy(
                        translatedSpotlightSummaries = putBounded(st.translatedSpotlightSummaries, repoId, trSummary, maxSize = 40),
                        spotlightTranslatedIds = st.spotlightTranslatedIds + repoId,
                        translatingSpotlightId = if (st.translatingSpotlightId == repoId) null else st.translatingSpotlightId,
                    )
                }
            } else {
                _ui.update { st ->
                    st.copy(translatingSpotlightId = if (st.translatingSpotlightId == repoId) null else st.translatingSpotlightId)
                }
                showToast("Already in English or no translatable text")
            }
        }
    }

    fun clearCacheStorage(): String {
        prefs.clearFeedCache()
        viewModelScope.launch {
            val clearedStats = repo.clearCacheBrain()
            _ui.update { it.copy(cacheBrainStats = clearedStats) }
        }
        val bytes = ApkInstaller.clearDownloadedApksAndCache(appContext)
        val mb = String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        showToast("Cleared $mb of downloaded APKs & cache")
        return mb
    }
}
