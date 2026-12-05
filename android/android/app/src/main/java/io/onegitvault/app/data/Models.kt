package io.onegitvault.app.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class RepoOwner(
    val login: String = "",
    @SerialName("avatar_url") val avatarUrl: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class RepoLicense(
    val key: String = "",
    val name: String = "",
    @SerialName("spdx_id") val spdxId: String = "",
)

@Immutable
@Serializable
data class ReleaseAsset(
    val id: Long = 0,
    val name: String = "",
    val size: Long = 0,
    @SerialName("download_count") val downloadCount: Long = 0,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    @SerialName("content_type") val contentType: String = "",
    @SerialName("is_apk") val isApk: Boolean = false,
    @SerialName("release_tag") val releaseTag: String? = null,
    @SerialName("release_name") val releaseName: String? = null,
    @SerialName("release_url") val releaseUrl: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    val digest: String? = null,
)

@Immutable
@Serializable
data class LatestRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    @SerialName("html_url") val htmlUrl: String? = null,
    val body: String? = null,
    val assets: List<ReleaseAsset> = emptyList(),
)

@Immutable
@Serializable
data class Repository(
    val id: Long = 0,
    val name: String = "",
    @SerialName("full_name") val fullName: String = "",
    val description: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("stargazers_count") val stargazersCount: Long = 0,
    @SerialName("forks_count") val forksCount: Long = 0,
    @SerialName("open_issues_count") val openIssuesCount: Long = 0,
    @SerialName("watchers_count") val watchersCount: Long = 0,
    val language: String? = null,
    val topics: List<String> = emptyList(),
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("pushed_at") val pushedAt: String = "",
    @SerialName("clone_url") val cloneUrl: String = "",
    @SerialName("default_branch") val defaultBranch: String = "main",
    val owner: RepoOwner = RepoOwner(),
    val license: RepoLicense? = null,
    @SerialName("has_apks") val hasApks: Boolean = false,
    @SerialName("apk_count") val apkCount: Int? = null,
    @SerialName("latest_release") val latestRelease: LatestRelease? = null,
)

@Serializable
data class CategoryMeta(
    val id: String = "",
    val label: String = "",
    val icon: String = "",
    val query: String = "",
    val description: String = "",
)

@Serializable
data class SpotlightKeyword(
    val label: String = "",
    val query: String = "",
)

@Serializable
data class FetchRepositoriesResult(
    val repositories: List<Repository> = emptyList(),
    @SerialName("total_count") val totalCount: Long = 0,
    @SerialName("has_more") val hasMore: Boolean = false,
    val page: Int = 1,
    @SerialName("from_cache") val fromCache: Boolean = false,
    @SerialName("is_rate_limit") val isRateLimit: Boolean = false,
    @SerialName("pending_candidates") val pendingCandidates: List<Repository> = emptyList(),
)

@Immutable
@Serializable
data class ReadmeSummary(
    val headline: String = "",
    val highlights: List<String> = emptyList(),
    @SerialName("hero_media_url") val heroMediaUrl: String? = null,
)

@Serializable
data class RepoDetailBundle(
    val repo: Repository = Repository(),
    @SerialName("readme_markdown") val readmeMarkdown: String = "",
    val summary: ReadmeSummary = ReadmeSummary(),
    val releases: List<LatestRelease> = emptyList(),
    @SerialName("apk_assets") val apkAssets: List<ReleaseAsset> = emptyList(),
    @SerialName("viewer_has_starred") val viewerHasStarred: Boolean = false,
    @SerialName("viewer_is_watching") val viewerIsWatching: Boolean = false,
)

@Serializable
data class McpBlueprint(
    val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val badge: String = "",
    val description: String = "",
    @SerialName("default_server_name") val defaultServerName: String = "",
    @SerialName("default_target_hint") val defaultTargetHint: String = "",
    @SerialName("target_label") val targetLabel: String = "",
    val tools: List<String> = emptyList(),
    val resources: List<String> = emptyList(),
    @SerialName("recommended_repos") val recommendedRepos: List<String> = emptyList(),
)

@Serializable
data class EdgeCaseVectorMeta(
    val id: String = "",
    val label: String = "",
    @SerialName("short_label") val shortLabel: String = "",
    val description: String = "",
    @SerialName("default_severity") val defaultSeverity: String = "high",
)

@Serializable
data class AppDomainMeta(
    val id: String = "",
    val label: String = "",
    @SerialName("context_hint") val contextHint: String = "",
)

@Immutable
@Serializable
data class AppMetaBundle(
    @SerialName("apk_categories") val apkCategories: List<CategoryMeta> = emptyList(),
    @SerialName("explore_categories") val exploreCategories: List<CategoryMeta> = emptyList(),
    @SerialName("spotlight_keywords") val spotlightKeywords: List<SpotlightKeyword> = emptyList(),
    @SerialName("mcp_blueprints") val mcpBlueprints: List<McpBlueprint> = emptyList(),
    @SerialName("edge_case_vectors") val edgeCaseVectors: List<EdgeCaseVectorMeta> = emptyList(),
    @SerialName("app_domains") val appDomains: List<AppDomainMeta> = emptyList(),
)

@Serializable
data class McpArtifact(
    val filename: String = "",
    val language: String = "",
    val content: String = "",
)

@Serializable
data class SyntheticTestCase(
    val id: String = "",
    val index: Int = 0,
    val domain: String = "",
    val vector: String = "",
    @SerialName("vector_label") val vectorLabel: String = "",
    val severity: String = "",
    val locale: String = "",
    @SerialName("input_prompt") val inputPrompt: String = "",
    @SerialName("context_snippet") val contextSnippet: String? = null,
    @SerialName("expected_assertion") val expectedAssertion: String = "",
    @SerialName("metric_target") val metricTarget: String = "",
    @SerialName("canary_token") val canaryToken: String? = null,
)

@Serializable
data class SuiteSummary(
    val total: Int = 0,
    @SerialName("by_vector") val byVector: Map<String, Int> = emptyMap(),
    @SerialName("by_severity") val bySeverity: Map<String, Int> = emptyMap(),
    @SerialName("generation_ms") val generationMs: Long = 0,
)

@Serializable
data class GeneratedSuiteBundle(
    val cases: List<SyntheticTestCase> = emptyList(),
    val summary: SuiteSummary = SuiteSummary(),
)

@Serializable
data class ProbeExecutionResult(
    @SerialName("case_id") val caseId: String = "",
    val vector: String = "",
    val status: Int = 0,
    @SerialName("latency_ms") val latencyMs: Long = 0,
    val passed: Boolean = false,
    val reason: String = "",
    @SerialName("response_preview") val responsePreview: String = "",
)

@Serializable
data class GitHubUserProfile(
    val login: String = "",
    val name: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
)

@Serializable
data class RateLimitInfo(
    @SerialName("core_limit") val coreLimit: Long = 60,
    @SerialName("core_remaining") val coreRemaining: Long = 60,
    @SerialName("core_reset_epoch") val coreResetEpoch: Long = 0,
    @SerialName("search_limit") val searchLimit: Long = 10,
    @SerialName("search_remaining") val searchRemaining: Long = 10,
    @SerialName("search_reset_epoch") val searchResetEpoch: Long = 0,
    @SerialName("is_authenticated") val isAuthenticated: Boolean = false,
)

@Serializable
data class UserAndRateResult(
    val user: GitHubUserProfile? = null,
    @SerialName("rate_limit") val rateLimit: RateLimitInfo = RateLimitInfo(),
)

@Serializable
data class AppUpdateInfo(
    @SerialName("has_update") val hasUpdate: Boolean = false,
    @SerialName("current_version") val currentVersion: String = "3.1.0",
    @SerialName("latest_version") val latestVersion: String = "3.1.0",
    @SerialName("release_name") val releaseName: String = "",
    @SerialName("release_body") val releaseBody: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    @SerialName("release_url") val releaseUrl: String = "",
    @SerialName("apk_download_url") val apkDownloadUrl: String? = null,
    @SerialName("apk_name") val apkName: String? = null,
    @SerialName("apk_size") val apkSize: Long? = null,
    @SerialName("apk_digest") val apkDigest: String? = null,
)

@Serializable
data class DeviceCodeSession(
    @SerialName("device_code") val deviceCode: String = "",
    @SerialName("user_code") val userCode: String = "",
    @SerialName("verification_uri") val verificationUri: String = "https://github.com/login/device",
    @SerialName("expires_in") val expiresIn: Long = 900,
    val interval: Long = 5,
)

@Serializable
data class DevicePollResult(
    val status: String = "pending",
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("next_interval_sec") val nextIntervalSec: Long = 5,
    val message: String? = null,
)

@Serializable
data class BuilderRankInfo(
    val title: String = "Repo Scout",
    @SerialName("min_score") val minScore: Int = 0,
    @SerialName("next_title") val nextTitle: String? = null,
    @SerialName("next_target") val nextTarget: Int? = null,
)

@Serializable
data class DailyHabitState(
    @SerialName("streak_days") val streakDays: Int = 0,
    @SerialName("best_streak") val bestStreak: Int = 0,
    @SerialName("last_goal_completed_date") val lastGoalCompletedDate: String = "",
    @SerialName("last_active_date") val lastActiveDate: String = "",
    @SerialName("today_date") val todayDate: String = "",
    @SerialName("today_reviewed_keys") val todayReviewedKeys: List<String> = emptyList(),
    @SerialName("total_reviewed") val totalReviewed: Int = 0,
    @SerialName("total_saved") val totalSaved: Int = 0,
    @SerialName("total_cowatched") val totalCowatched: Int = 0,
    @SerialName("lang_counts") val langCounts: Map<String, Int> = emptyMap(),
)

@Immutable
@Serializable
data class DevDnaSnapshot(
    @SerialName("streak_days") val streakDays: Int = 0,
    @SerialName("best_streak") val bestStreak: Int = 0,
    @SerialName("today_count") val todayCount: Int = 0,
    @SerialName("daily_goal") val dailyGoal: Int = 5,
    @SerialName("daily_completed") val dailyCompleted: Boolean = false,
    @SerialName("total_reviewed") val totalReviewed: Int = 0,
    @SerialName("total_saved") val totalSaved: Int = 0,
    @SerialName("total_cowatched") val totalCowatched: Int = 0,
    val rank: BuilderRankInfo = BuilderRankInfo(),
    @SerialName("progress_pct") val progressPct: Int = 0,
    @SerialName("top_languages") val topLanguages: List<String> = emptyList(),
    @SerialName("persona_headline") val personaHeadline: String = "Open-Source Explorer",
    @SerialName("share_text") val shareText: String = "",
)

@Serializable
data class HabitUpdateResult(
    val state: DailyHabitState = DailyHabitState(),
    val snapshot: DevDnaSnapshot = DevDnaSnapshot(),
    @SerialName("completed_just_now") val completedJustNow: Boolean = false,
)

@Serializable
data class SharedRoomRepoItem(
    val repo: Repository = Repository(),
    @SerialName("added_by") val addedBy: String = "You",
    @SerialName("added_at") val addedAt: String = "",
    val note: String? = null,
    val reaction: String? = null,
)

@Serializable
data class SharedRoomPartner(
    @SerialName("gist_id") val gistId: String = "",
    val label: String = "Friend",
    val items: List<SharedRoomRepoItem> = emptyList(),
    @SerialName("last_synced_at") val lastSyncedAt: String? = null,
)

@Serializable
data class SharedVaultRoom(
    val id: String = "",
    @SerialName("room_name") val roomName: String = "Co-Watch Room",
    @SerialName("my_gist_id") val myGistId: String? = null,
    @SerialName("my_label") val myLabel: String = "You",
    @SerialName("my_items") val myItems: List<SharedRoomRepoItem> = emptyList(),
    @SerialName("friend_gist_id") val friendGistId: String? = null,
    @SerialName("friend_label") val friendLabel: String = "Friend",
    @SerialName("friend_items") val friendItems: List<SharedRoomRepoItem> = emptyList(),
    val partners: List<SharedRoomPartner> = emptyList(),
    @SerialName("last_synced_at") val lastSyncedAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("room_pin") val roomPin: String? = null,
    @SerialName("public_pin") val publicPin: Boolean = true,
)

@Serializable
data class MergedSharedRepo(
    val key: String = "",
    val repo: Repository = Repository(),
    @SerialName("in_mine") val inMine: Boolean = false,
    @SerialName("in_friend") val inFriend: Boolean = false,
    val status: String = "mine",
    @SerialName("my_item") val myItem: SharedRoomRepoItem? = null,
    @SerialName("friend_item") val friendItem: SharedRoomRepoItem? = null,
    @SerialName("partner_items") val partnerItems: List<SharedRoomRepoItem> = emptyList(),
    @SerialName("contributor_labels") val contributorLabels: List<String> = emptyList(),
    @SerialName("contributor_count") val contributorCount: Int = 1,
    @SerialName("latest_added_at") val latestAddedAt: String = "",
)

@Serializable
data class SharedSyncResult(
    val ok: Boolean = false,
    val room: SharedVaultRoom = SharedVaultRoom(),
    val message: String = "",
    @SerialName("share_code") val shareCode: String? = null,
    val warning: String? = null,
)

@Serializable
data class VaultAnnotation(
    val note: String = "",
    val tags: List<String> = emptyList(),
    @SerialName("watch_releases") val watchReleases: Boolean = false,
    @SerialName("installed_package") val installedPackage: String? = null,
    @SerialName("installed_version") val installedVersion: String? = null,
    @SerialName("in_desktop_queue") val inDesktopQueue: Boolean = false,
)

@Serializable
data class VaultBackupBundle(
    val version: Int = 1,
    @SerialName("exported_at") val exportedAt: String = "",
    val bookmarks: List<Repository> = emptyList(),
    val folders: List<VaultFolder> = emptyList(),
    val annotations: Map<String, VaultAnnotation> = emptyMap(),
    val interests: List<String> = emptyList(),
    val history: List<Repository> = emptyList(),
)

@Serializable
data class VaultFolder(
    val id: String = "",
    val name: String = "",
    @SerialName("repo_ids") val repoIds: List<Long> = emptyList(),
)

@Serializable
data class PersonalGistPayload(
    val version: Int = 3,
    val updatedAt: String = "",
    val bookmarks: List<Repository> = emptyList(),
    val folders: List<VaultFolder> = emptyList(),
    val annotations: Map<String, VaultAnnotation> = emptyMap(),
    val interests: List<String> = emptyList(),
)

@Serializable
data class PersonalGistFound(
    @SerialName("gist_id") val gistId: String = "",
    val payload: PersonalGistPayload = PersonalGistPayload(),
)

enum class AppThemeMode { SYSTEM, DARK, LIGHT, AMOLED }
enum class MainTab { DISCOVER, ANDROID_APPS, SPOTLIGHT, AI_LAB, VAULT }

@Serializable
data class PersistedTabFilters(
    val activeTab: String = MainTab.DISCOVER.name,
    val discoverMode: String = "apk",
    val isApkScope: Boolean = true,
    val discoverCategory: String = "android-apks",
    val discoverSort: String = "stars",
    val discoverPeriod: String = "today",
    val discoverMinStars: Long = 0L,
    val discoverLanguage: String = "",
    val androidCategory: String = "android-apks",
    val androidSort: String = "stars",
    val androidLanguage: String = "",
    val trendingScope: String = "apk",
    val trendingPeriod: String = "daily",
    val trendingLanguage: String = "",
    val spotlightSort: String = "today",
    val spotlightKeyword: String = "",
    val aiLabSection: String = "mcp",
    val mcpFilter: String = "all",
    val evalFilter: String = "all",
    val aiLabSort: String = "today",
    val vaultSubTab: String = "saved",
    val selectedFolderId: String? = null,
)

@Serializable
data class CachedFeedEntry(
    val key: String = "",
    @SerialName("cached_at_ms") val cachedAtMs: Long = 0L,
    val result: FetchRepositoriesResult = FetchRepositoriesResult(),
)

@Serializable
data class CachedDetailEntry(
    val slug: String = "",
    @SerialName("cached_at_ms") val cachedAtMs: Long = 0L,
    val bundle: RepoDetailBundle = RepoDetailBundle(),
)

@Serializable
data class DiskApkCacheEntry(
    val slug: String = "",
    @SerialName("has_apk") val hasApk: Boolean = false,
    @SerialName("cached_at_ms") val cachedAtMs: Long = 0L,
    val release: LatestRelease? = null,
)

@Serializable
data class PublicGistResult(
    @SerialName("gist_id") val gistId: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

enum class SignerMatchStatus { NEW_INSTALL, MATCHED, MISMATCH, UNKNOWN }

data class PermissionHighlight(
    val permission: String,
    val label: String,
    val isSensitive: Boolean,
)

data class ApkSecurityAudit(
    val packageName: String,
    val appLabel: String,
    val apkVersionName: String,
    val installedVersionName: String? = null,
    val apkSignerSha256: String? = null,
    val installedSignerSha256: String? = null,
    val signerMatchStatus: SignerMatchStatus = SignerMatchStatus.UNKNOWN,
    val requestedPermissions: List<String> = emptyList(),
    val newPermissions: List<PermissionHighlight> = emptyList(),
)

data class InstalledAppRepoMatch(
    val app: InstalledAppSummary,
    val repo: Repository?,
    val isAlreadyTracked: Boolean = false,
)

@Immutable
data class ApkDownloadState(
    val filename: String = "",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val statusText: String = "Connecting...",
    val isActive: Boolean = true,
)

@Immutable
@Serializable
data class CacheBrainTelemetry(
    @SerialName("corpus_repos") val corpusRepos: Int = 0,
    @SerialName("pinned_repos") val pinnedRepos: Int = 0,
    @SerialName("verified_apk_repos") val verifiedApkRepos: Int = 0,
    @SerialName("indexed_tokens") val indexedTokens: Int = 0,
    @SerialName("cached_feeds") val cachedFeeds: Int = 0,
    @SerialName("cached_etags") val cachedEtags: Int = 0,
    @SerialName("total_events") val totalEvents: Int = 0,
    @SerialName("total_etags_saved") val totalEtagsSaved: Int = 0,
    @SerialName("total_coalesced_hits") val totalCoalescedHits: Int = 0,
    @SerialName("top_languages") val topLanguages: List<String> = emptyList(),
    @SerialName("top_topics") val topTopics: List<String> = emptyList(),
    @SerialName("prefetch_order") val prefetchOrder: List<String> = emptyList(),
    @SerialName("storage_bytes") val storageBytes: Long = 0L,
)

@Serializable
data class AdaptivePrefetchPlan(
    @SerialName("ordered_tabs") val orderedTabs: List<String> = emptyList(),
    @SerialName("preferred_topics") val preferredTopics: List<String> = emptyList(),
    @SerialName("preferred_languages") val preferredLanguages: List<String> = emptyList(),
)
