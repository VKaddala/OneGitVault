package io.onegitvault.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecurePrefs(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val securePrefs by lazy {
        context.getSharedPreferences(PREFS_SECURE_VAULT, Context.MODE_PRIVATE)
    }

    private val statePrefs by lazy {
        context.getSharedPreferences(PREFS_NATIVE_STATE, Context.MODE_PRIVATE)
    }

    private val widgetPrefs by lazy {
        context.getSharedPreferences(PREFS_WIDGET, Context.MODE_PRIVATE)
    }

    private val offlinePrefs by lazy {
        context.getSharedPreferences(PREFS_OFFLINE_CACHE, Context.MODE_PRIVATE)
    }

    private val feedPrefs by lazy {
        context.getSharedPreferences(PREFS_FEED_CACHE, Context.MODE_PRIVATE)
    }

    private val detailPrefs by lazy {
        context.getSharedPreferences(PREFS_DETAIL_CACHE, Context.MODE_PRIVATE)
    }

    private val apkCachePrefs by lazy {
        context.getSharedPreferences(PREFS_APK_CACHE, Context.MODE_PRIVATE)
    }

    // ─── Encrypted GitHub PAT (100% compatible with prior Java MainActivity keystore format) ───
    fun saveSecureToken(token: String?): Boolean {
        return try {
            val clean = token?.trim().orEmpty()
            if (clean.isEmpty()) {
                securePrefs.edit().remove(KEY_ENCRYPTED_PAT).apply()
                return true
            }
            val key = getOrCreateMasterKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(clean.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(iv.size + ciphertext.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
            securePrefs.edit()
                .putString(KEY_ENCRYPTED_PAT, Base64.encodeToString(combined, Base64.NO_WRAP))
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getSecureToken(): String {
        return try {
            val encoded = securePrefs.getString(KEY_ENCRYPTED_PAT, null)
            if (encoded.isNullOrEmpty()) return ""
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 13) return ""
            val iv = combined.copyOfRange(0, 12)
            val ciphertext = combined.copyOfRange(12, combined.size)
            val key = getOrCreateMasterKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    // ─── Local Vault & App State ───
    fun loadBookmarks(): List<Repository> = loadJson(KEY_BOOKMARKS, emptyList())
    fun saveBookmarks(list: List<Repository>) = saveJson(KEY_BOOKMARKS, list)

    fun loadFolders(): List<VaultFolder> = loadJson(KEY_FOLDERS, emptyList())
    fun saveFolders(list: List<VaultFolder>) = saveJson(KEY_FOLDERS, list)

    fun loadAnnotations(): Map<String, VaultAnnotation> = loadJson(KEY_ANNOTATIONS, emptyMap())
    fun saveAnnotations(map: Map<String, VaultAnnotation>) = saveJson(KEY_ANNOTATIONS, map)

    fun loadSharedRooms(): List<SharedVaultRoom> = loadJson(KEY_SHARED_ROOMS, emptyList())
    fun saveSharedRooms(rooms: List<SharedVaultRoom>) = saveJson(KEY_SHARED_ROOMS, rooms)

    fun loadHabitState(): DailyHabitState = loadJson(KEY_HABIT_STATE, DailyHabitState())
    fun saveHabitState(state: DailyHabitState) = saveJson(KEY_HABIT_STATE, state)

    fun loadInterests(): List<String> = loadJson(KEY_INTERESTS, listOf("android", "ai", "rust", "kotlin"))
    fun saveInterests(list: List<String>) = saveJson(KEY_INTERESTS, list)

    fun getThemeMode(): AppThemeMode {
        val raw = statePrefs.getString(KEY_THEME_MODE, AppThemeMode.DARK.name) ?: AppThemeMode.DARK.name
        return runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.DARK)
    }
    fun setThemeMode(mode: AppThemeMode) {
        statePrefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun getDynamicColor(): Boolean = statePrefs.getBoolean(KEY_DYNAMIC_COLOR, false)
    fun setDynamicColor(enabled: Boolean) {
        statePrefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun getCompactCards(): Boolean = statePrefs.getBoolean(KEY_COMPACT_CARDS, false)
    fun setCompactCards(compact: Boolean) {
        statePrefs.edit().putBoolean(KEY_COMPACT_CARDS, compact).apply()
    }

    fun getMorningBriefDismissedDate(): String = statePrefs.getString(KEY_BRIEF_DISMISSED_DATE, "") ?: ""
    fun setMorningBriefDismissedDate(dateKey: String) {
        statePrefs.edit().putString(KEY_BRIEF_DISMISSED_DATE, dateKey).apply()
    }

    fun getPersonalGistId(): String = statePrefs.getString(KEY_PERSONAL_GIST_ID, "") ?: ""
    fun setPersonalGistId(id: String) {
        statePrefs.edit().putString(KEY_PERSONAL_GIST_ID, id).apply()
    }

    fun getOAuthClientId(): String = statePrefs.getString(KEY_OAUTH_CLIENT_ID, "") ?: ""
    fun setOAuthClientId(id: String) {
        statePrefs.edit().putString(KEY_OAUTH_CLIENT_ID, id.trim()).apply()
    }

    fun getCachedUser(): GitHubUserProfile? = loadJson<GitHubUserProfile?>(KEY_USER_PROFILE, null)
    fun saveCachedUser(profile: GitHubUserProfile?) {
        if (profile == null) statePrefs.edit().remove(KEY_USER_PROFILE).apply()
        else saveJson(KEY_USER_PROFILE, profile)
    }

    fun loadHistory(): List<Repository> = loadJson(KEY_HISTORY, emptyList())
    fun saveHistory(list: List<Repository>) = saveJson(KEY_HISTORY, list.take(30))

    fun loadSearchHistory(): List<String> = loadJson(KEY_SEARCH_HISTORY, emptyList())
    fun saveSearchHistory(list: List<String>) = saveJson(KEY_SEARCH_HISTORY, list.take(12))

    fun loadTabFilters(): PersistedTabFilters = loadJson(KEY_TAB_FILTERS, PersistedTabFilters())
    fun saveTabFilters(filters: PersistedTabFilters) = saveJson(KEY_TAB_FILTERS, filters)

    fun saveOfflineRepoBundle(bundle: RepoDetailBundle) {
        try {
            val capped = bundle.copy(readmeMarkdown = bundle.readmeMarkdown.take(160_000))
            val key = bundle.repo.id.toString()
            val allKeys = offlinePrefs.all.keys.toList()
            val ed = offlinePrefs.edit()
            if (!allKeys.contains(key) && allKeys.size >= MAX_OFFLINE_SNAPSHOTS) {
                allKeys.take((allKeys.size - MAX_OFFLINE_SNAPSHOTS) + 1).forEach { ed.remove(it) }
            }
            ed.putString(key, json.encodeToString(capped)).apply()
        } catch (_: Exception) {
        }
    }

    fun loadOfflineRepoBundle(repoId: Long): RepoDetailBundle? {
        val raw = offlinePrefs.getString(repoId.toString(), null) ?: return null
        return try {
            json.decodeFromString<RepoDetailBundle>(raw)
        } catch (_: Exception) {
            null
        }
    }

    fun removeOfflineRepoBundle(repoId: Long) {
        offlinePrefs.edit().remove(repoId.toString()).apply()
    }

    // ─── Persistent Cross-Restart Feed Cache (Prevents wasted API calls after short relaunch) ───
    private fun storageKeyFor(rawKey: String): String =
        Integer.toHexString(rawKey.hashCode()) + "_" + rawKey.length

    fun loadFeedCache(cacheKey: String): CachedFeedEntry? {
        val raw = feedPrefs.getString(storageKeyFor(cacheKey), null) ?: return null
        return runCatching {
            val entry = json.decodeFromString<CachedFeedEntry>(raw)
            if (entry.key == cacheKey && entry.result.repositories.isNotEmpty()) entry else null
        }.getOrNull()
    }

    fun isFeedCacheFresh(entry: CachedFeedEntry, nowMs: Long = System.currentTimeMillis()): Boolean =
        entry.cachedAtMs > 0L && (nowMs - entry.cachedAtMs) in 0L..FEED_CACHE_FRESH_TTL_MS

    fun saveFeedCache(cacheKey: String, result: FetchRepositoriesResult, nowMs: Long = System.currentTimeMillis()) {
        if (result.repositories.isEmpty() || result.fromCache) return
        runCatching {
            val sKey = storageKeyFor(cacheKey)
            val entry = CachedFeedEntry(key = cacheKey, cachedAtMs = nowMs, result = result.copy(repositories = result.repositories.take(75)))
            val ed = feedPrefs.edit()
            val existing = feedPrefs.all
            if (!existing.containsKey(sKey) && existing.size >= MAX_FEED_CACHE_ENTRIES) {
                val oldestKeys = existing.entries
                    .mapNotNull { (k, v) ->
                        val ts = (v as? String)?.let {
                            runCatching { json.decodeFromString<CachedFeedEntry>(it).cachedAtMs }.getOrNull()
                        } ?: 0L
                        k to ts
                    }
                    .sortedBy { it.second }
                    .take((existing.size - MAX_FEED_CACHE_ENTRIES) + 1)
                    .map { it.first }
                oldestKeys.forEach { ed.remove(it) }
            }
            ed.putString(sKey, json.encodeToString(entry)).apply()
        }
    }

    fun clearFeedCache() {
        feedPrefs.edit().clear().apply()
        detailPrefs.edit().clear().apply()
        apkCachePrefs.edit().clear().apply()
    }

    fun loadApkCacheEntries(nowMs: Long = System.currentTimeMillis()): List<DiskApkCacheEntry> {
        val expiredKeys = mutableListOf<String>()
        val valid = mutableListOf<DiskApkCacheEntry>()
        apkCachePrefs.all.forEach { (k, v) ->
            val raw = v as? String ?: return@forEach
            val entry = runCatching { json.decodeFromString<DiskApkCacheEntry>(raw) }.getOrNull()
            if (entry == null || entry.slug.isBlank()) {
                expiredKeys.add(k)
            } else {
                val ttl = if (entry.hasApk) APK_CACHE_TTL_MS else NON_APK_CACHE_TTL_MS
                val age = nowMs - entry.cachedAtMs
                if (entry.cachedAtMs > 0L && age in 0L..ttl) {
                    valid.add(entry)
                } else {
                    expiredKeys.add(k)
                }
            }
        }
        if (expiredKeys.isNotEmpty()) {
            val ed = apkCachePrefs.edit()
            expiredKeys.forEach { ed.remove(it) }
            ed.apply()
        }
        return valid.sortedByDescending { it.cachedAtMs }.take(MAX_APK_CACHE_ENTRIES)
    }

    fun saveApkCacheEntries(entries: List<DiskApkCacheEntry>, nowMs: Long = System.currentTimeMillis()) {
        if (entries.isEmpty()) return
        runCatching {
            val ed = apkCachePrefs.edit()
            val existing = apkCachePrefs.all
            var projectedCount = existing.size
            entries.forEach { item ->
                val cleanSlug = item.slug.trim().lowercase()
                if (cleanSlug.contains('/')) {
                    val sKey = storageKeyFor("apk:$cleanSlug")
                    if (!existing.containsKey(sKey)) projectedCount++
                    val normalized = item.copy(
                        slug = cleanSlug,
                        cachedAtMs = if (item.cachedAtMs > 0L) item.cachedAtMs else nowMs,
                    )
                    ed.putString(sKey, json.encodeToString(normalized))
                }
            }
            if (projectedCount > MAX_APK_CACHE_ENTRIES) {
                val overflow = (projectedCount - MAX_APK_CACHE_ENTRIES).coerceAtLeast(1)
                existing.entries
                    .mapNotNull { (k, v) ->
                        val ts = (v as? String)?.let {
                            runCatching { json.decodeFromString<DiskApkCacheEntry>(it).cachedAtMs }.getOrNull()
                        } ?: 0L
                        k to ts
                    }
                    .sortedBy { it.second }
                    .take(overflow)
                    .forEach { ed.remove(it.first) }
            }
            ed.apply()
        }
    }

    fun loadRecentDetailCache(fullName: String): CachedDetailEntry? {
        val slug = fullName.trim().lowercase()
        val raw = detailPrefs.getString(storageKeyFor(slug), null) ?: return null
        return runCatching {
            val entry = json.decodeFromString<CachedDetailEntry>(raw)
            if (entry.slug == slug) entry else null
        }.getOrNull()
    }

    fun isDetailCacheFresh(entry: CachedDetailEntry, nowMs: Long = System.currentTimeMillis()): Boolean =
        entry.cachedAtMs > 0L && (nowMs - entry.cachedAtMs) in 0L..DETAIL_CACHE_FRESH_TTL_MS

    fun saveRecentDetailCache(bundle: RepoDetailBundle, nowMs: Long = System.currentTimeMillis()) {
        val slug = bundle.repo.fullName.trim().lowercase()
        if (slug.isEmpty()) return
        runCatching {
            val sKey = storageKeyFor(slug)
            val capped = bundle.copy(readmeMarkdown = bundle.readmeMarkdown.take(160_000))
            val entry = CachedDetailEntry(slug = slug, cachedAtMs = nowMs, bundle = capped)
            val ed = detailPrefs.edit()
            val existing = detailPrefs.all
            if (!existing.containsKey(sKey) && existing.size >= MAX_DETAIL_CACHE_ENTRIES) {
                val oldestKeys = existing.entries
                    .mapNotNull { (k, v) ->
                        val ts = (v as? String)?.let {
                            runCatching { json.decodeFromString<CachedDetailEntry>(it).cachedAtMs }.getOrNull()
                        } ?: 0L
                        k to ts
                    }
                    .sortedBy { it.second }
                    .take((existing.size - MAX_DETAIL_CACHE_ENTRIES) + 1)
                    .map { it.first }
                oldestKeys.forEach { ed.remove(it) }
            }
            ed.putString(sKey, json.encodeToString(entry)).apply()
        }
    }

    fun encodeBackupBundle(bundle: VaultBackupBundle): String = json.encodeToString(bundle)
    fun decodeBackupBundle(raw: String): VaultBackupBundle? = runCatching {
        json.decodeFromString<VaultBackupBundle>(raw)
    }.getOrNull()

    fun saveCrashReportSync(report: String) {
        runCatching {
            statePrefs.edit().putString(KEY_LAST_CRASH_REPORT, report.take(3_500)).commit()
        }
    }

    fun consumeCrashReport(): String? {
        return runCatching {
            val raw = statePrefs.getString(KEY_LAST_CRASH_REPORT, null)?.takeIf { it.isNotBlank() }
            if (raw != null) {
                statePrefs.edit().remove(KEY_LAST_CRASH_REPORT).apply()
            }
            raw
        }.getOrNull()
    }

    // ─── Home Screen Widgets Data Sync (preserves exact XML provider keys) ───
    fun saveTrendingWidgetRepos(repos: List<Repository>) {
        if (repos.isEmpty()) return
        val top = repos.first()
        val payload = json.encodeToString(
            mapOf(
                "name" to top.name,
                "full_name" to top.fullName,
                "description" to (top.description ?: "Open source repository on GitHub"),
                "language" to (top.language ?: "Open Source"),
                "stars" to top.stargazersCount.toString(),
            ),
        )
        widgetPrefs.edit().putString(KEY_WIDGET_TRENDING, payload).apply()
    }

    fun saveVaultWidgetRepo(repo: Repository?, tag: String = "", hasNewUpdate: Boolean = false) {
        if (repo == null) return
        val payload = json.encodeToString(
            mapOf(
                "name" to repo.name,
                "full_name" to repo.fullName,
                "description" to (repo.description ?: "Vault tracked repository"),
                "latest_tag" to tag.ifEmpty { repo.latestRelease?.tagName ?: "Tracked" },
                "has_new_update" to hasNewUpdate.toString(),
            ),
        )
        widgetPrefs.edit().putString(KEY_WIDGET_VAULT, payload).apply()
    }

    private inline fun <reified T> loadJson(key: String, defaultValue: T): T {
        val raw = statePrefs.getString(key, null) ?: return defaultValue
        return try {
            json.decodeFromString<T>(raw)
        } catch (_: Exception) {
            defaultValue
        }
    }

    private inline fun <reified T> saveJson(key: String, value: T) {
        try {
            statePrefs.edit().putString(key, json.encodeToString(value)).apply()
        } catch (_: Exception) {
        }
    }

    companion object {
        const val PREFS_SECURE_VAULT = "ogv_secure_vault_prefs"
        const val KEY_ENCRYPTED_PAT = "enc_pat_v1"
        const val KEYSTORE_ALIAS = "ogv_pat_master_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

        const val PREFS_NATIVE_STATE = "ogv_native_state_prefs"
        private const val KEY_BOOKMARKS = "bookmarks_v1"
        private const val KEY_FOLDERS = "folders_v1"
        private const val KEY_ANNOTATIONS = "annotations_v1"
        private const val KEY_SHARED_ROOMS = "shared_rooms_v1"
        private const val KEY_HABIT_STATE = "daily_habit_v1"
        private const val KEY_INTERESTS = "interests_v1"
        private const val KEY_THEME_MODE = "theme_mode_v1"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color_v1"
        private const val KEY_COMPACT_CARDS = "compact_cards_v1"
        private const val KEY_BRIEF_DISMISSED_DATE = "morning_brief_dismissed_date_v1"
        private const val KEY_PERSONAL_GIST_ID = "personal_gist_id_v1"
        private const val KEY_OAUTH_CLIENT_ID = "oauth_client_id_v1"
        private const val KEY_USER_PROFILE = "cached_user_v1"
        private const val KEY_HISTORY = "view_history_v1"
        private const val KEY_SEARCH_HISTORY = "search_history_v1"
        private const val KEY_TAB_FILTERS = "tab_filters_v1"
        private const val KEY_LAST_CRASH_REPORT = "last_crash_report_v1"

        const val PREFS_OFFLINE_CACHE = "ogv_offline_snapshots"
        private const val MAX_OFFLINE_SNAPSHOTS = 40

        const val PREFS_FEED_CACHE = "ogv_feed_cache_v1"
        private const val MAX_FEED_CACHE_ENTRIES = 24
        const val FEED_CACHE_FRESH_TTL_MS = 20L * 60L * 1000L

        const val PREFS_DETAIL_CACHE = "ogv_detail_cache_v1"
        private const val MAX_DETAIL_CACHE_ENTRIES = 18
        const val DETAIL_CACHE_FRESH_TTL_MS = 20L * 60L * 1000L

        const val PREFS_APK_CACHE = "ogv_apk_release_cache_v1"
        private const val MAX_APK_CACHE_ENTRIES = 250
        const val APK_CACHE_TTL_MS = 6L * 60L * 60L * 1000L
        const val NON_APK_CACHE_TTL_MS = 12L * 60L * 60L * 1000L

        const val PREFS_WIDGET = "ogv_widget_prefs"
        const val KEY_WIDGET_TRENDING = "widget_trending_json"
        const val KEY_WIDGET_VAULT = "widget_vault_json"
    }
}
