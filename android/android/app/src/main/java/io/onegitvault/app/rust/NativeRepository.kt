package io.onegitvault.app.rust

import io.onegitvault.app.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class NativeRepository(private val prefs: SecurePrefs) {

    private val codec = RustJson.codec

    @Serializable
    private data class ReposWrapper(val repositories: List<Repository> = emptyList())

    @Serializable
    private data class ExportWrapper(val content: String = "")

    @Serializable
    private data class ProbeWrapper(val results: List<ProbeExecutionResult> = emptyList())

    @Serializable
    private data class MergedWrapper(val merged: List<MergedSharedRepo> = emptyList())

    @Serializable
    private data class RoomsWrapper(val rooms: List<SharedVaultRoom> = emptyList())

    @Serializable
    private data class ToggleWrapper(val success: Boolean = false)

    @Serializable
    private data class GistIdWrapper(val gist_id: String = "")

    @Serializable
    private data class PersonalGistPullWrapper(val found: PersonalGistFound? = null)

    @Serializable
    private data class ReleaseCheckItem(
        val full_name: String = "",
        val tag_name: String = "",
        val published_at: String = "",
        val html_url: String = "",
        val has_apk: Boolean = false,
    )

    @Serializable
    private data class ReleaseCheckWrapper(val releases: List<ReleaseCheckItem> = emptyList())

    @Serializable
    private data class TranslateWrapper(
        val translated: String = "",
        val did_translate: Boolean = false,
    )

    @Serializable
    private data class TranslateBatchWrapper(
        val translated: List<String> = emptyList(),
        val did_translate: Boolean = false,
    )

    @Serializable
    private data class AppRepoLookupWrapper(
        val repo: Repository? = null,
    )

    @Serializable
    private data class EnrichApkWrapper(
        val releases: Map<String, LatestRelease> = emptyMap(),
    )

    private fun todayLocalKey(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(Date())
    }

    private fun yesterdayLocalKey(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(cal.time)
    }

    private fun nowIsoUtc(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    suspend fun getAppMeta(): AppMetaBundle = withContext(Dispatchers.Default) {
        RustJson.call<AppMetaBundle>("get_meta").getOrDefault(AppMetaBundle())
    }

    fun discoverCacheKey(
        categoryId: String,
        searchQuery: String,
        sort: String,
        period: String,
        minStars: Long,
        language: String,
        isApkTab: Boolean,
        ignoreFilters: Boolean,
    ): String {
        val cleanQ = searchQuery.trim().lowercase(Locale.ROOT)
        val directUser = ignoreFilters && cleanQ.isNotEmpty()
        return if (directUser) {
            "discover_q3|$cleanQ"
        } else {
            "discover|$categoryId|$cleanQ|$sort|$period|${language.trim().lowercase(Locale.ROOT)}|$isApkTab|$minStars"
        }
    }

    fun trendingCacheKey(scope: String, period: String, language: String): String =
        "trending|$scope|$period|${language.trim().lowercase(Locale.ROOT)}"

    fun verifiedApkCacheKey(
        categoryId: String,
        searchQuery: String,
        sort: String,
        language: String,
    ): String = "verified_apk_v3|$categoryId|${searchQuery.trim().lowercase(Locale.ROOT)}|$sort|${language.trim().lowercase(Locale.ROOT)}"

    fun aiLabCacheKey(kind: String, filter: String, searchQuery: String, sort: String): String =
        "ailab|$kind|$filter|${searchQuery.trim().lowercase(Locale.ROOT)}|$sort"

    fun peekCachedFeed(cacheKey: String): CachedFeedEntry? = prefs.loadFeedCache(cacheKey)

    fun isFeedFresh(entry: CachedFeedEntry): Boolean = isAdaptiveFeedFresh(entry.key, entry)

    fun isAdaptiveFeedFresh(cacheKey: String, entry: CachedFeedEntry, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (entry.cachedAtMs <= 0L || nowMs < entry.cachedAtMs) return false
        val ttlMs = when {
            cacheKey.startsWith("verified_apk") -> {
                // Dormant APK collections (>14d since latest push) stay valid longer to save GitHub calls
                2L * 60L * 60L * 1000L
            }
            cacheKey.startsWith("discover|") && cacheKey.contains("|all|") -> {
                45L * 60L * 1000L
            }
            cacheKey.startsWith("discover_q3|") || cacheKey.startsWith("discover_q2|") -> {
                12L * 60L * 1000L
            }
            else -> SecurePrefs.FEED_CACHE_FRESH_TTL_MS
        }
        return (nowMs - entry.cachedAtMs) <= ttlMs
    }

    suspend fun initCacheBrain(storageDir: String, pinnedRepoIds: List<Long>): CacheBrainTelemetry =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("storage_dir", storageDir)
                put("pinned_repo_ids", codec.encodeToJsonElement(pinnedRepoIds))
            }.toString()
            RustJson.call<CacheBrainTelemetry>("cache_brain_init", payload)
                .getOrDefault(CacheBrainTelemetry())
        }

    suspend fun flushCacheBrain(): Long = withContext(Dispatchers.IO) {
        val res = RustJson.call<JsonObject>("cache_brain_flush", "{}").getOrNull()
        res?.get("bytes")?.toString()?.toLongOrNull() ?: 0L
    }

    suspend fun queryLocalCorpus(
        query: String,
        apkOnly: Boolean = false,
        categoryId: String = "all",
        language: String = "",
        limit: Int = 30,
    ): List<Repository> = withContext(Dispatchers.Default) {
        val payload = buildJsonObject {
            put("query", query)
            put("apk_only", apkOnly)
            put("category_id", categoryId)
            put("language", language)
            put("limit", limit)
        }.toString()
        RustJson.call<ReposWrapper>("cache_brain_query_local", payload)
            .getOrDefault(ReposWrapper()).repositories
    }

    suspend fun recordTasteSignal(
        repo: Repository,
        kind: String,
        tab: String = "discover",
        category: String = "all",
    ): CacheBrainTelemetry = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("repo", codec.encodeToJsonElement(repo))
            put("kind", kind)
            put("tab", tab)
            put("category", category)
        }.toString()
        RustJson.call<CacheBrainTelemetry>("cache_brain_record_signal", payload)
            .getOrDefault(CacheBrainTelemetry())
    }

    suspend fun rerankWithBandit(
        repos: List<Repository>,
        mode: String = "spotlight",
        seenIds: Set<Long> = emptySet(),
    ): List<Repository> = withContext(Dispatchers.Default) {
        if (repos.size <= 2) return@withContext repos
        val payload = buildJsonObject {
            put("repositories", codec.encodeToJsonElement(repos))
            put("mode", mode)
            put("seen_ids", codec.encodeToJsonElement(seenIds.toList()))
        }.toString()
        RustJson.call<ReposWrapper>("cache_brain_rerank", payload)
            .getOrNull()?.repositories?.takeIf { it.isNotEmpty() } ?: repos
    }

    suspend fun getAdaptivePrefetchPlan(): AdaptivePrefetchPlan = withContext(Dispatchers.Default) {
        RustJson.call<AdaptivePrefetchPlan>("cache_brain_prefetch_plan", "{}")
            .getOrDefault(AdaptivePrefetchPlan())
    }

    suspend fun getCacheBrainStats(): CacheBrainTelemetry = withContext(Dispatchers.Default) {
        RustJson.call<CacheBrainTelemetry>("cache_brain_stats", "{}")
            .getOrDefault(CacheBrainTelemetry())
    }

    suspend fun clearCacheBrain(): CacheBrainTelemetry = withContext(Dispatchers.IO) {
        RustJson.call<CacheBrainTelemetry>("cache_brain_clear", "{}")
            .getOrDefault(CacheBrainTelemetry())
    }

    suspend fun warmRustApkCacheFromDisk(): Int = withContext(Dispatchers.IO) {
        val entries = prefs.loadApkCacheEntries()
        if (entries.isEmpty()) return@withContext 0
        val payload = buildJsonObject {
            put("entries", codec.encodeToJsonElement(entries))
        }.toString()
        val res = RustJson.call<kotlinx.serialization.json.JsonObject>("warm_apk_release_cache", payload).getOrNull()
        res?.get("loaded")?.toString()?.toIntOrNull() ?: 0
    }

    fun saveApkReleaseCacheFromRepos(repos: List<Repository>, negativeSlugs: List<String> = emptyList()) {
        val nowMs = System.currentTimeMillis()
        val entries = mutableListOf<DiskApkCacheEntry>()
        repos.forEach { repo ->
            val rel = repo.latestRelease
            if (rel != null && (repo.hasApks || rel.assets.any { it.isApk })) {
                entries.add(
                    DiskApkCacheEntry(
                        slug = repo.fullName.lowercase(),
                        hasApk = true,
                        cachedAtMs = nowMs,
                        release = rel,
                    )
                )
            }
        }
        negativeSlugs.forEach { slug ->
            entries.add(DiskApkCacheEntry(slug = slug.lowercase(), hasApk = false, cachedAtMs = nowMs, release = null))
        }
        if (entries.isNotEmpty()) {
            prefs.saveApkCacheEntries(entries, nowMs)
        }
    }

    fun saveVerifiedApkFeedSnapshot(
        categoryId: String,
        searchQuery: String,
        sort: String,
        language: String,
        repositories: List<Repository>,
        totalCount: Long,
        hasMore: Boolean,
    ) {
        if (repositories.isEmpty()) return
        val key = verifiedApkCacheKey(categoryId, searchQuery, sort, language)
        prefs.saveFeedCache(
            key,
            FetchRepositoriesResult(
                repositories = repositories,
                totalCount = totalCount,
                hasMore = hasMore,
                page = 1,
                fromCache = false,
            ),
        )
    }

    private suspend inline fun fetchWithDiskCache(
        diskCacheKey: String?,
        forceRefresh: Boolean,
        fallbackScope: String,
        crossinline block: () -> Result<FetchRepositoriesResult>,
    ): FetchRepositoriesResult {
        if (diskCacheKey != null && !forceRefresh) {
            val cached = prefs.loadFeedCache(diskCacheKey)
            if (cached != null && isAdaptiveFeedFresh(diskCacheKey, cached)) {
                return cached.result.copy(fromCache = true)
            }
        }
        val live = block().getOrNull()
        if (live != null && live.repositories.isNotEmpty()) {
            if (diskCacheKey != null && !live.fromCache) {
                prefs.saveFeedCache(diskCacheKey, live)
            }
            return live
        }
        if (diskCacheKey != null) {
            val stale = prefs.loadFeedCache(diskCacheKey)
            if (stale != null && stale.result.repositories.isNotEmpty()) {
                return stale.result.copy(fromCache = true)
            }
        }
        return live ?: FetchRepositoriesResult(
            repositories = getCuratedSnapshot(fallbackScope),
            fromCache = true,
        )
    }

    suspend fun getCuratedSnapshot(scope: String): List<Repository> = withContext(Dispatchers.Default) {
        val payload = buildJsonObject { put("scope", scope) }.toString()
        RustJson.call<ReposWrapper>("get_curated_snapshot", payload)
            .getOrDefault(ReposWrapper()).repositories
    }

    suspend fun fetchRepositories(
        categoryId: String,
        searchQuery: String,
        sort: String,
        page: Int,
        isApkTab: Boolean,
        minStars: Long = 0,
        period: String = "today",
        language: String = "",
        ignoreFilters: Boolean = false,
        forceRefresh: Boolean = false,
        perPage: Int = 75,
    ): FetchRepositoriesResult = withContext(Dispatchers.IO) {
        val diskKey = if (page == 1) {
            discoverCacheKey(categoryId, searchQuery, sort, period, minStars, language, isApkTab, ignoreFilters)
        } else null
        val payload = buildJsonObject {
            put("category_id", categoryId)
            put("search_query", searchQuery)
            put("sort", sort)
            put("period", period)
            put("language", language)
            put("page", page)
            put("per_page", perPage)
            put("is_apk_tab", isApkTab)
            put("min_stars", minStars)
            put("ignore_filters", ignoreFilters)
            put("force_refresh", forceRefresh)
            put("token", prefs.getSecureToken())
        }.toString()
        fetchWithDiskCache(diskKey, forceRefresh, if (isApkTab) "apks" else "global") {
            RustJson.call("github_fetch_repos", payload)
        }
    }

    suspend fun fetchVerifiedApkApps(
        categoryId: String,
        searchQuery: String,
        sort: String,
        language: String,
        page: Int,
        forceRefresh: Boolean = false,
        maxVerify: Int = 10,
    ): FetchRepositoriesResult = withContext(Dispatchers.IO) {
        val diskKey = if (page == 1) {
            verifiedApkCacheKey(categoryId, searchQuery, sort, language)
        } else null
        if (diskKey != null && !forceRefresh) {
            val cached = prefs.loadFeedCache(diskKey)
            if (cached != null && isAdaptiveFeedFresh(diskKey, cached) && cached.result.repositories.isNotEmpty()) {
                return@withContext cached.result.copy(fromCache = true)
            }
        }
        val payload = buildJsonObject {
            put("category_id", categoryId)
            put("search_query", searchQuery)
            put("sort", sort)
            put("language", language)
            put("page", page)
            put("max_verify", maxVerify)
            put("force_refresh", forceRefresh)
            put("token", prefs.getSecureToken())
        }.toString()
        val live = RustJson.call<FetchRepositoriesResult>("fetch_verified_apk_apps", payload).getOrNull()
        if (live != null && live.repositories.isNotEmpty()) {
            saveApkReleaseCacheFromRepos(live.repositories)
            if (diskKey != null && !live.fromCache) {
                prefs.saveFeedCache(diskKey, live)
            }
            return@withContext live
        }
        if (diskKey != null) {
            val stale = prefs.loadFeedCache(diskKey)
            if (stale != null && stale.result.repositories.isNotEmpty()) {
                return@withContext stale.result.copy(fromCache = true)
            }
        }
        live ?: FetchRepositoriesResult(repositories = emptyList(), hasMore = false)
    }

    suspend fun fetchTrending(
        scope: String,
        period: String,
        language: String,
        forceRefresh: Boolean = false,
    ): FetchRepositoriesResult = withContext(Dispatchers.IO) {
        val diskKey = trendingCacheKey(scope, period, language)
        val payload = buildJsonObject {
            put("scope", scope)
            put("period", period)
            put("language", language)
            put("force_refresh", forceRefresh)
            put("token", prefs.getSecureToken())
        }.toString()
        val res = fetchWithDiskCache(diskKey, forceRefresh, if (scope == "apk") "apks" else "global") {
            RustJson.call("github_fetch_trending", payload)
        }
        if (res.repositories.isNotEmpty()) {
            prefs.saveTrendingWidgetRepos(res.repositories)
        }
        res
    }

    suspend fun fetchAiLabRepos(
        kind: String,
        filter: String,
        searchQuery: String,
        sort: String,
        page: Int,
        forceRefresh: Boolean = false,
        perPage: Int = 60,
    ): FetchRepositoriesResult = withContext(Dispatchers.IO) {
        val diskKey = if (page == 1) aiLabCacheKey(kind, filter, searchQuery, sort) else null
        val payload = buildJsonObject {
            put("kind", kind)
            put("filter", filter)
            put("search_query", searchQuery)
            put("sort", sort)
            put("page", page)
            put("per_page", perPage)
            put("force_refresh", forceRefresh)
            put("token", prefs.getSecureToken())
        }.toString()
        fetchWithDiskCache(diskKey, forceRefresh, kind) {
            RustJson.call("github_fetch_ai_lab", payload)
        }
    }

    suspend fun fetchRepoDetailBundle(repo: Repository, forceRefresh: Boolean = false): Result<RepoDetailBundle> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            val cached = prefs.loadRecentDetailCache(repo.fullName)
            if (cached != null && prefs.isDetailCacheFresh(cached) && cached.bundle.readmeMarkdown.isNotBlank()) {
                return@withContext Result.success(cached.bundle)
            }
        }
        val payload = buildJsonObject {
            put("full_name", repo.fullName)
            put("repo", codec.encodeToJsonElement(repo))
            put("force_refresh", forceRefresh)
            put("token", prefs.getSecureToken())
        }.toString()
        val res = RustJson.call<RepoDetailBundle>("github_fetch_repo_bundle", payload)
        res.onSuccess { bundle ->
            if (bundle.readmeMarkdown.isNotBlank()) {
                prefs.saveRecentDetailCache(bundle)
            }
        }
        res
    }

    suspend fun fetchFastReadmeSummary(repo: Repository): ReadmeSummary = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("repo", codec.encodeToJsonElement(repo))
            put("token", prefs.getSecureToken())
        }.toString()
        RustJson.call<ReadmeSummary>("github_fast_readme_summary", payload)
            .getOrDefault(ReadmeSummary(headline = repo.description ?: "Open-source project built on GitHub."))
    }

    suspend fun fetchRepoBySlug(slug: String): Result<Repository> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("full_name", slug)
            put("token", prefs.getSecureToken())
        }.toString()
        RustJson.call("github_fetch_repo_by_slug", payload)
    }

    suspend fun toggleStar(fullName: String, star: Boolean): Result<Boolean> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("full_name", fullName)
            put("star", star)
            put("token", prefs.getSecureToken())
        }.toString()
        RustJson.call<ToggleWrapper>("github_toggle_star", payload).map { it.success }
    }

    suspend fun toggleWatch(fullName: String, watch: Boolean): Result<Boolean> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("full_name", fullName)
            put("watch", watch)
            put("token", prefs.getSecureToken())
        }.toString()
        RustJson.call<ToggleWrapper>("github_toggle_watch", payload).map { it.success }
    }

    suspend fun fetchUserAndLimits(): UserAndRateResult = withContext(Dispatchers.IO) {
        val payload = buildJsonObject { put("token", prefs.getSecureToken()) }.toString()
        val res = RustJson.call<UserAndRateResult>("github_check_user", payload)
            .getOrDefault(UserAndRateResult())
        if (res.user != null) {
            prefs.saveCachedUser(res.user)
        }
        res
    }

    suspend fun fetchStarredRepos(): Result<List<Repository>> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject { put("token", prefs.getSecureToken()) }.toString()
        RustJson.call<ReposWrapper>("github_fetch_starred", payload).map { it.repositories }
    }

    suspend fun fetchWatchedRepos(): Result<List<Repository>> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject { put("token", prefs.getSecureToken()) }.toString()
        RustJson.call<ReposWrapper>("github_fetch_watched", payload).map { it.repositories }
    }

    suspend fun startOAuthDeviceFlow(clientId: String): Result<DeviceCodeSession> = withContext(Dispatchers.IO) {
        prefs.setOAuthClientId(clientId)
        val payload = buildJsonObject { put("client_id", clientId) }.toString()
        RustJson.call("github_oauth_device_start", payload)
    }

    suspend fun pollOAuthDeviceFlow(clientId: String, deviceCode: String, interval: Long): Result<DevicePollResult> =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("client_id", clientId)
                put("device_code", deviceCode)
                put("interval", interval)
            }.toString()
            RustJson.call("github_oauth_device_poll", payload)
        }

    // ─── AI Lab Engine ───
    suspend fun generateMcpArtifact(
        domainId: String,
        stack: String,
        serverName: String,
        transport: String,
        targetHint: String,
    ): McpArtifact = withContext(Dispatchers.Default) {
        val payload = buildJsonObject {
            put("domain_id", domainId)
            put("stack", stack)
            put("server_name", serverName)
            put("transport", transport)
            put("target_hint", targetHint)
        }.toString()
        RustJson.call<McpArtifact>("generate_mcp_artifact", payload).getOrDefault(McpArtifact())
    }

    suspend fun generateSyntheticSuite(
        domain: String,
        vectors: List<String>,
        count: Int,
        seed: Int,
        customContext: String,
    ): GeneratedSuiteBundle = withContext(Dispatchers.Default) {
        val payload = buildJsonObject {
            put("domain", domain)
            put("vectors", codec.encodeToJsonElement(vectors))
            put("count", count)
            put("seed", seed)
            put("custom_system_context", customContext)
        }.toString()
        RustJson.call<GeneratedSuiteBundle>("generate_synthetic_suite", payload)
            .getOrDefault(GeneratedSuiteBundle())
    }

    suspend fun exportSyntheticSuite(
        format: String,
        domainLabel: String,
        cases: List<SyntheticTestCase>,
    ): String = withContext(Dispatchers.Default) {
        val payload = buildJsonObject {
            put("format", format)
            put("domain_label", domainLabel)
            put("cases", codec.encodeToJsonElement(cases))
        }.toString()
        RustJson.call<ExportWrapper>("export_synthetic_suite", payload)
            .getOrDefault(ExportWrapper()).content
    }

    suspend fun runEndpointStressTest(
        endpointUrl: String,
        apiKey: String,
        model: String,
        cases: List<SyntheticTestCase>,
    ): Result<List<ProbeExecutionResult>> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("endpoint_url", endpointUrl)
            put("api_key", apiKey)
            put("model", model)
            put("cases", codec.encodeToJsonElement(cases.take(8)))
        }.toString()
        RustJson.call<ProbeWrapper>("run_endpoint_stress_test", payload).map { it.results }
    }

    // ─── Habit & Dev DNA ───
    suspend fun getHabitSnapshot(): DevDnaSnapshot = withContext(Dispatchers.Default) {
        val cur = prefs.loadHabitState()
        val payload = buildJsonObject {
            put("state", codec.encodeToJsonElement(cur))
            put("today_date", todayLocalKey())
            put("yesterday_date", yesterdayLocalKey())
        }.toString()
        val res = RustJson.call<HabitUpdateResult>("daily_habit_snapshot", payload)
            .getOrElse { return@withContext DevDnaSnapshot() }
        prefs.saveHabitState(res.state)
        res.snapshot
    }

    suspend fun recordRepoEngagement(repo: Repository, kind: String = "view"): HabitUpdateResult =
        withContext(Dispatchers.Default) {
            val cur = prefs.loadHabitState()
            val payload = buildJsonObject {
                put("state", codec.encodeToJsonElement(cur))
                put("repo_full_name", repo.fullName)
                if (repo.language != null) put("language", repo.language)
                put("kind", kind)
                put("today_date", todayLocalKey())
                put("yesterday_date", yesterdayLocalKey())
            }.toString()
            val res = RustJson.call<HabitUpdateResult>("daily_habit_record", payload)
                .getOrElse { HabitUpdateResult(state = cur) }
            prefs.saveHabitState(res.state)
            res
        }

    // ─── Shared Watch Rooms ───
    suspend fun mergeSharedRoom(room: SharedVaultRoom): List<MergedSharedRepo> = withContext(Dispatchers.Default) {
        val payload = buildJsonObject { put("room", codec.encodeToJsonElement(room)) }.toString()
        RustJson.call<MergedWrapper>("shared_room_merge", payload)
            .getOrDefault(MergedWrapper()).merged
    }

    suspend fun pushSharedRoom(room: SharedVaultRoom): SharedSyncResult = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("room", codec.encodeToJsonElement(room))
            put("token", prefs.getSecureToken())
            put("now_iso", nowIsoUtc())
        }.toString()
        RustJson.call<SharedSyncResult>("shared_room_push", payload)
            .getOrElse { SharedSyncResult(ok = false, room = room, message = it.message ?: "Push failed") }
    }

    suspend fun syncSharedRoom(room: SharedVaultRoom): SharedSyncResult = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("room", codec.encodeToJsonElement(room))
            put("token", prefs.getSecureToken())
            put("now_iso", nowIsoUtc())
        }.toString()
        RustJson.call<SharedSyncResult>("shared_room_sync", payload)
            .getOrElse { SharedSyncResult(ok = false, room = room, message = it.message ?: "Sync failed") }
    }

    suspend fun joinFriendSharedRoom(code: String): SharedSyncResult = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("code", code)
            put("token", prefs.getSecureToken())
            put("now_iso", nowIsoUtc())
        }.toString()
        RustJson.call<SharedSyncResult>("shared_room_join", payload)
            .getOrElse { SharedSyncResult(ok = false, message = it.message ?: "Join failed") }
    }

    suspend fun discoverSharedRooms(): Result<List<SharedVaultRoom>> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("token", prefs.getSecureToken())
            put("now_iso", nowIsoUtc())
        }.toString()
        RustJson.call<RoomsWrapper>("shared_room_discover", payload).map { it.rooms }
    }

    // ─── Personal Vault Cloud Gist Sync ───
    suspend fun syncBookmarksToCloud(
        bookmarks: List<Repository>,
        interests: List<String>,
        folders: List<VaultFolder> = emptyList(),
        annotations: Map<String, VaultAnnotation> = emptyMap(),
    ): Result<String> = withContext(Dispatchers.IO) {
        val payloadObj = buildJsonObject {
            put("version", 3)
            put("updatedAt", nowIsoUtc())
            put("bookmarks", codec.encodeToJsonElement(bookmarks))
            put("folders", codec.encodeToJsonElement(folders))
            put("annotations", codec.encodeToJsonElement(annotations))
            put("interests", codec.encodeToJsonElement(interests))
        }
        val callPayload = buildJsonObject {
            put("token", prefs.getSecureToken())
            put("gist_id", prefs.getPersonalGistId())
            put("payload", payloadObj)
        }.toString()
        RustJson.call<GistIdWrapper>("github_personal_gist_push", callPayload).map { res ->
            if (res.gist_id.isNotEmpty()) prefs.setPersonalGistId(res.gist_id)
            res.gist_id
        }
    }

    suspend fun pullBookmarksFromCloud(): Result<PersonalGistFound?> = withContext(Dispatchers.IO) {
        val callPayload = buildJsonObject {
            put("token", prefs.getSecureToken())
        }.toString()
        RustJson.call<PersonalGistPullWrapper>("github_personal_gist_pull", callPayload).map { res ->
            res.found?.also { found ->
                if (found.gistId.isNotEmpty()) prefs.setPersonalGistId(found.gistId)
            }
        }
    }

    suspend fun publishPublicGist(
        filename: String,
        description: String,
        content: String,
    ): Result<PublicGistResult> = withContext(Dispatchers.IO) {
        val callPayload = buildJsonObject {
            put("token", prefs.getSecureToken())
            put("filename", filename)
            put("description", description)
            put("content", content)
        }.toString()
        RustJson.call("github_publish_public_gist", callPayload)
    }

    suspend fun findRepoForInstalledApp(
        packageName: String,
        appLabel: String,
        knownSlug: String?,
    ): Repository? = withContext(Dispatchers.IO) {
        val callPayload = buildJsonObject {
            put("package_name", packageName)
            put("app_label", appLabel)
            if (!knownSlug.isNullOrBlank()) put("known_slug", knownSlug)
            put("token", prefs.getSecureToken())
        }.toString()
        RustJson.call<AppRepoLookupWrapper>("github_find_app_repo", callPayload)
            .getOrNull()?.repo
    }

    // ─── Updates & Release Radar ───
    suspend fun checkAppUpdate(currentVersion: String): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("current_version", currentVersion)
            put("token", prefs.getSecureToken())
        }.toString()
        RustJson.call("check_app_update", payload)
    }

    suspend fun checkLatestReleasesBatch(fullNames: List<String>): Map<String, Pair<String, Boolean>> =
        withContext(Dispatchers.IO) {
            if (fullNames.isEmpty()) return@withContext emptyMap()
            val payload = buildJsonObject {
                put("full_names", codec.encodeToJsonElement(fullNames))
                put("token", prefs.getSecureToken())
            }.toString()
            val items = RustJson.call<ReleaseCheckWrapper>("check_vault_latest_releases", payload)
                .getOrDefault(ReleaseCheckWrapper()).releases
            items.associate { it.full_name.lowercase() to (it.tag_name to it.has_apk) }
        }

    suspend fun enrichAndroidApkReleases(fullNames: List<String>): Map<String, LatestRelease> =
        withContext(Dispatchers.IO) {
            if (fullNames.isEmpty()) return@withContext emptyMap()
            val payload = buildJsonObject {
                put("full_names", codec.encodeToJsonElement(fullNames.take(30)))
                put("token", prefs.getSecureToken())
            }.toString()
            val releases = RustJson.call<EnrichApkWrapper>("enrich_android_apks", payload)
                .getOrDefault(EnrichApkWrapper())
                .releases
            if (releases.isNotEmpty()) {
                val nowMs = System.currentTimeMillis()
                val hitEntries = releases.entries.mapNotNull { (slug, rel) ->
                    if (rel.assets.any { it.isApk }) {
                        DiskApkCacheEntry(slug = slug.lowercase(), hasApk = true, cachedAtMs = nowMs, release = rel)
                    } else null
                }
                if (hitEntries.isNotEmpty()) {
                    prefs.saveApkCacheEntries(hitEntries, nowMs)
                }
            }
            releases
        }

    suspend fun translateMarkdown(markdown: String): Pair<String, Boolean> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("markdown", markdown)
        }.toString()
        val res = RustJson.call<TranslateWrapper>("translate_markdown", payload)
            .getOrDefault(TranslateWrapper(translated = markdown, did_translate = false))
        res.translated to res.did_translate
    }

    suspend fun translateBatch(texts: List<String>): Pair<List<String>, Boolean> = withContext(Dispatchers.IO) {
        if (texts.isEmpty()) return@withContext texts to false
        val payload = buildJsonObject {
            put("texts", codec.encodeToJsonElement(texts))
        }.toString()
        val res = RustJson.call<TranslateBatchWrapper>("translate_batch", payload)
            .getOrDefault(TranslateBatchWrapper(translated = texts, did_translate = false))
        res.translated.ifEmpty { texts } to res.did_translate
    }
}
