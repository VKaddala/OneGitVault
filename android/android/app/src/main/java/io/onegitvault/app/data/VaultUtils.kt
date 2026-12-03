package io.onegitvault.app.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ReleaseVersionStatus {
    UPDATE_AVAILABLE,
    UP_TO_DATE,
    AHEAD,
    UNKNOWN,
}

data class InstalledAppSummary(
    val packageName: String,
    val appLabel: String,
    val versionName: String,
    val isSystemApp: Boolean = false,
    val isSideloaded: Boolean = false,
)

object VaultUtils {

    private val NON_REPO_ROOTS = setOf(
        "about", "apps", "collections", "contact", "customer-stories", "enterprise",
        "events", "explore", "features", "issues", "login", "marketplace", "new",
        "notifications", "orgs", "pricing", "pulls", "search", "security",
        "settings", "signup", "site", "sponsors", "topics", "trending", "users",
    )

    private val GITHUB_URL_REGEX = Regex(
        """(?:https?://)?(?:www\.)?github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)""",
        RegexOption.IGNORE_CASE,
    )

    private val SLUG_ONLY_REGEX = Regex(
        """^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)$""",
    )

    /**
     * Extracts a canonical "owner/repo" slug from a GitHub URL, shared post text, or bare slug.
     * Ignores top-level GitHub routes (/settings, /trending, /topics, etc.).
     */
    fun extractGitHubRepoSlug(rawInput: String?): String? {
        val trimmed = rawInput?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        val urlMatch = GITHUB_URL_REGEX.find(trimmed)
        val rawOwner: String
        val rawRepo: String
        if (urlMatch != null) {
            rawOwner = urlMatch.groupValues[1]
            rawRepo = urlMatch.groupValues[2]
        } else {
            val slugMatch = SLUG_ONLY_REGEX.matchEntire(trimmed) ?: return null
            rawOwner = slugMatch.groupValues[1]
            rawRepo = slugMatch.groupValues[2]
        }

        val owner = rawOwner.trim()
        val repo = rawRepo
            .substringBefore('#')
            .substringBefore('?')
            .removeSuffix(".git")
            .trim()
        if (owner.isEmpty() || repo.isEmpty()) return null
        if (NON_REPO_ROOTS.contains(owner.lowercase(Locale.ROOT))) return null
        return "$owner/$repo"
    }

    /**
     * Parses numeric version components (e.g. "v1.12.4-beta2" -> [1, 12, 4]) cleanly.
     */
    fun normalizeVersionNumbers(raw: String?): List<Int> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        val core = text
            .replace(Regex("""^[vV](?=\d)"""), "")
            .substringBefore('+')
            .substringBefore('-')
        val nums = Regex("""\d+""").findAll(core).mapNotNull { it.value.toIntOrNull() }.toList()
        return nums.take(6)
    }

    fun formatCleanVersion(raw: String?): String {
        val t = raw?.trim().orEmpty()
        return t.removePrefix("v").removePrefix("V").ifBlank { t }
    }

    /**
     * Compares an installed Android app versionName against a GitHub release tag.
     */
    fun compareReleaseVersions(installedVer: String?, latestTag: String?): ReleaseVersionStatus {
        val instNums = normalizeVersionNumbers(installedVer)
        val tagNums = normalizeVersionNumbers(latestTag)
        if (instNums.isEmpty() || tagNums.isEmpty()) return ReleaseVersionStatus.UNKNOWN

        val maxLen = maxOf(instNums.size, tagNums.size)
        for (i in 0 until maxLen) {
            val a = instNums.getOrElse(i) { 0 }
            val b = tagNums.getOrElse(i) { 0 }
            if (b > a) return ReleaseVersionStatus.UPDATE_AVAILABLE
            if (a > b) return ReleaseVersionStatus.AHEAD
        }
        return ReleaseVersionStatus.UP_TO_DATE
    }

    /**
     * Matches Vault repositories by slug, description, language, topics, personal notes, and tags.
     * Supports "#tag" queries to jump straight to custom tags.
     */
    fun matchesVaultQuery(
        repo: Repository,
        annotation: VaultAnnotation?,
        rawQuery: String,
    ): Boolean {
        val clean = rawQuery.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return true
        val tags = annotation?.tags.orEmpty().map { it.lowercase(Locale.ROOT) }
        val tokens = clean.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        val hay = buildString {
            append(repo.fullName.lowercase(Locale.ROOT)).append(' ')
            append((repo.description ?: "").lowercase(Locale.ROOT)).append(' ')
            append((repo.language ?: "").lowercase(Locale.ROOT)).append(' ')
            append(repo.topics.joinToString(" ").lowercase(Locale.ROOT)).append(' ')
            append((annotation?.note ?: "").lowercase(Locale.ROOT)).append(' ')
            append((annotation?.installedPackage ?: "").lowercase(Locale.ROOT)).append(' ')
            append(tags.joinToString(" ") { "#$it $it" })
        }
        val hayCompact = hay.replace(Regex("""[\s\-_/.]+"""), "")
        val cleanCompact = clean.replace(Regex("""[\s\-_/.#]+"""), "")
        if (cleanCompact.length >= 3 && hayCompact.contains(cleanCompact)) {
            return true
        }
        return tokens.all { tok ->
            if (tok.startsWith("#")) {
                val tagQ = tok.removePrefix("#")
                tagQ.isEmpty() || tags.any { it.contains(tagQ) }
            } else {
                hay.contains(tok)
            }
        }
    }

    fun renameFolder(folders: List<VaultFolder>, folderId: String, newName: String): List<VaultFolder> {
        val clean = newName.trim()
        if (clean.isEmpty()) return folders
        return folders.map { f ->
            if (f.id == folderId) f.copy(name = clean) else f
        }
    }

    fun deleteFolder(folders: List<VaultFolder>, folderId: String): List<VaultFolder> =
        folders.filterNot { it.id == folderId }

    fun mergeBackupBundle(
        currentBookmarks: List<Repository>,
        currentFolders: List<VaultFolder>,
        currentAnnotations: Map<String, VaultAnnotation>,
        backup: VaultBackupBundle,
    ): Triple<List<Repository>, List<VaultFolder>, Map<String, VaultAnnotation>> {
        val mergedBookmarks = (currentBookmarks + backup.bookmarks).distinctBy { it.id }

        val folderById = LinkedHashMap<String, VaultFolder>()
        currentFolders.forEach { folderById[it.id] = it }
        backup.folders.forEach { incoming ->
            val bySameName = folderById.values.find { it.name.equals(incoming.name, ignoreCase = true) }
            if (bySameName != null) {
                folderById[bySameName.id] = bySameName.copy(
                    repoIds = (bySameName.repoIds + incoming.repoIds).distinct(),
                )
            } else {
                folderById[incoming.id] = incoming
            }
        }

        val mergedAnnotations = currentAnnotations.toMutableMap()
        backup.annotations.forEach { (key, inc) ->
            val cur = mergedAnnotations[key]
            if (cur == null) {
                mergedAnnotations[key] = inc
            } else {
                mergedAnnotations[key] = cur.copy(
                    note = cur.note.ifBlank { inc.note },
                    tags = (cur.tags + inc.tags).distinct(),
                    watchReleases = cur.watchReleases || inc.watchReleases,
                    installedPackage = cur.installedPackage ?: inc.installedPackage,
                    installedVersion = cur.installedVersion ?: inc.installedVersion,
                )
            }
        }
        return Triple(mergedBookmarks, folderById.values.toList(), mergedAnnotations)
    }

    fun exportVaultAsMarkdown(
        bookmarks: List<Repository>,
        folders: List<VaultFolder>,
        annotations: Map<String, VaultAnnotation>,
    ): String = buildString {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        append("# OneGitVault Bookmarks ($date)\n\n")
        val bookmarkById = bookmarks.associateBy { it.id }
        val categorizedIds = HashSet<Long>()

        folders.forEach { folder ->
            val items = folder.repoIds.mapNotNull { bookmarkById[it] }
            if (items.isNotEmpty()) {
                append("## ${folder.name}\n\n")
                items.forEach { r ->
                    categorizedIds.add(r.id)
                    appendMarkdownRepoLine(r, annotations[r.id.toString()])
                }
                append('\n')
            }
        }

        val uncategorized = bookmarks.filterNot { categorizedIds.contains(it.id) }
        if (uncategorized.isNotEmpty()) {
            append(if (folders.isEmpty()) "## Saved Repositories\n\n" else "## Uncategorized\n\n")
            uncategorized.forEach { r ->
                appendMarkdownRepoLine(r, annotations[r.id.toString()])
            }
            append('\n')
        }
    }

    private fun StringBuilder.appendMarkdownRepoLine(repo: Repository, ann: VaultAnnotation?) {
        val stars = if (repo.stargazersCount >= 1000) String.format(Locale.US, "%.1fk★", repo.stargazersCount / 1000.0) else "${repo.stargazersCount}★"
        val lang = repo.language?.takeIf { it.isNotBlank() }?.let { " · `$it`" } ?: ""
        append("- **[${repo.fullName}](${repo.htmlUrl})** ($stars$lang)")
        repo.description?.takeIf { it.isNotBlank() }?.let { append(" — $it") }
        append('\n')
        if (!ann?.note.isNullOrBlank()) {
            append("  - Note: ${ann?.note}\n")
        }
        if (!ann?.tags.isNullOrEmpty()) {
            append("  - Tags: ${ann?.tags?.joinToString(" ") { "#$it" }}\n")
        }
    }

    /**
     * Composes a combined Claude Desktop / Cursor / VS Code mcp.json from multiple MCP repositories.
     */
    fun generateCombinedMcpConfig(repos: List<Repository>): String {
        val selected = repos.distinctBy { it.id }.take(8)
        if (selected.isEmpty()) return "{\n  \"mcpServers\": {}\n}\n"

        val entries = selected.map { repo ->
            val key = repo.name
                .lowercase(Locale.ROOT)
                .replace(Regex("""[^a-z0-9_-]"""), "-")
                .trim('-')
                .ifBlank { "mcp-${repo.id}" }
            val lang = repo.language?.lowercase(Locale.ROOT).orEmpty()
            val fullLower = repo.fullName.lowercase(Locale.ROOT)
            val (command, args) = when {
                lang == "python" || fullLower.contains("fastmcp") -> "uvx" to listOf(repo.name)
                lang == "go" -> "go" to listOf("run", "github.com/${repo.fullName}@latest")
                lang == "rust" -> "cargo" to listOf("install", "--git", "https://github.com/${repo.fullName}")
                else -> "npx" to listOf("-y", "@${repo.owner.login.lowercase(Locale.ROOT).ifBlank { "modelcontextprotocol" }}/${repo.name}")
            }
            val argsJson = args.joinToString(", ") { "\"${escapeJson(it)}\"" }
            """    "${escapeJson(key)}": {
      "command": "$command",
      "args": [$argsJson]
    }"""
        }

        return "{\n  \"mcpServers\": {\n${entries.joinToString(",\n")}\n  }\n}\n"
    }

    private fun escapeJson(s: String): String = s
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")

    // ─── Known Android FOSS Package ID -> GitHub Repository Mapping ───
    private val KNOWN_FOSS_PACKAGES: Map<String, String> = mapOf(
        "org.schabi.newpipe" to "TeamNewPipe/NewPipe",
        "com.junkfood.seal" to "JunkFood02/Seal",
        "eu.kanade.tachiyomi" to "tachiyomiorg/tachiyomi",
        "app.mihon" to "mihonapp/mihon",
        "com.github.libretube" to "libre-tube/LibreTube",
        "InfinityLoop1309.NewPipeEnhanced" to "InfinityLoop1309/PipePipe",
        "de.danoeh.antennapod" to "AntennaPod/AntennaPod",
        "com.termux" to "termux/termux-app",
        "com.nutomic.syncthingandroid" to "Catfriend1/syncthing-android",
        "org.keepassdx.android" to "Kunzisoft/KeePassDX",
        "dev.patrickgold.florisboard" to "florisboard/florisboard",
        "com.nononsenseapps.feeder" to "spacecowboy/Feeder",
        "dev.imranr.obtainium" to "ImranR98/Obtainium",
        "org.localsend.localsend_app" to "localsend/localsend",
        "org.breezyweather" to "breezy-weather/breezy-weather",
        "com.zionhuang.music" to "z-huang/InnerTune",
        "com.x8bit.bitwarden" to "bitwarden/android",
        "net.mullvad.mullvadvpn" to "mullvad/mullvadvpn-app",
        "com.tailscale.ipn" to "tailscale/tailscale-android",
        "com.beemdevelopment.aegis" to "beemdevelopment/Aegis",
        "io.ente.photos" to "ente-io/ente",
        "com.fsck.k9" to "thunderbird/thunderbird-android",
        "com.nextcloud.client" to "nextcloud/android",
        "io.homeassistant.companion.android" to "home-assistant/android",
        "org.videolan.vlc" to "videolan/vlc-android",
        "org.xbmc.kodi" to "xbmc/xbmc",
        "com.ichi2.anki" to "ankidroid/Anki-Android",
        "com.aurora.store" to "whyorean/AuroraStore",
        "com.looker.droidify" to "Droid-ify/client",
        "com.machiav3lli.fdroid" to "NeoApplications/Neo-Store",
        "com.v2ray.ang" to "2dust/v2rayNG",
        "app.organicmaps" to "organicmaps/organicmaps",
        "net.osmand" to "osmandapp/OsmAnd",
        "net.osmand.plus" to "osmandapp/OsmAnd",
        "org.fossify.gallery" to "FossifyOrg/Gallery",
        "org.fossify.filemanager" to "FossifyOrg/File-Manager",
        "org.fossify.messages" to "FossifyOrg/Messages",
        "org.fossify.musicplayer" to "FossifyOrg/Music-Player",
        "org.fossify.notes" to "FossifyOrg/Notes",
        "com.aefyr.sai" to "Aefyr/SAI",
        "com.automattic.simplenote" to "Automattic/simplenote-android",
        "io.github.huskydg.magisk" to "HuskyDG/magisk-files",
        "com.topjohnwu.magisk" to "topjohnwu/Magisk",
    )

    fun knownGitHubSlugForPackage(packageName: String): String? {
        val clean = packageName.trim()
        KNOWN_FOSS_PACKAGES[clean]?.let { return it }
        return KNOWN_FOSS_PACKAGES.entries.find { it.key.equals(clean, ignoreCase = true) }?.value
    }

    /**
     * Generates a GitHub-ready Awesome-List Markdown README for any Vault folder or collection.
     */
    fun buildAwesomeListMarkdown(
        title: String,
        subtitle: String,
        repos: List<Repository>,
        annotations: Map<String, VaultAnnotation>,
    ): String = buildString {
        val cleanTitle = title.trim().ifBlank { "Curated Open-Source Stack" }
        append("# Awesome $cleanTitle [![Curated with OneGitVault](https://img.shields.io/badge/Curated%20with-OneGitVault-38BDF8?style=flat-square)](https://github.com)\n\n")
        if (subtitle.isNotBlank()) {
            append("> $subtitle\n\n")
        }
        append("## Repositories (${repos.size})\n\n")
        repos.forEach { r ->
            val ann = annotations[r.id.toString()]
            val starsLabel = if (r.stargazersCount >= 1000) String.format(Locale.US, "%.1fk★", r.stargazersCount / 1000.0) else "${r.stargazersCount}★"
            val lang = r.language?.takeIf { it.isNotBlank() }?.let { " · `$it`" } ?: ""
            append("- **[${r.fullName}](${r.htmlUrl})** (`$starsLabel`$lang)")
            r.description?.takeIf { it.isNotBlank() }?.let { append(" — ${it.replace("\n", " ")}") }
            append('\n')
            ann?.note?.takeIf { it.isNotBlank() }?.let { n ->
                append("  - _Note:_ ${n.replace("\n", " ")}\n")
            }
            if (!ann?.tags.isNullOrEmpty()) {
                append("  - _Tags:_ ${ann?.tags?.joinToString(" ") { "`#$it`" }}\n")
            }
        }
        append("\n---\n_Generated on mobile by OneGitVault._\n")
    }

    /**
     * Generates ready-to-run shell commands to clone queued repositories on macOS/Linux/WSL.
     */
    fun buildDesktopHandoffBash(repos: List<Repository>, personalGistId: String = ""): String = buildString {
        append("#!/usr/bin/env bash\n")
        append("set -e\n\n")
        append("mkdir -p ogv-handoff && cd ogv-handoff\n\n")
        repos.distinctBy { it.id }.forEach { r ->
            val cloneUrl = r.cloneUrl.ifBlank { "https://github.com/${r.fullName}.git" }
            append("echo \"Cloning ${r.fullName}...\"\n")
            append("git clone \"$cloneUrl\" || true\n")
        }
        if (personalGistId.isNotBlank()) {
            append("\n# Optional: pull latest Vault JSON straight from your Secret Gist:\n")
            append("# gh gist view $personalGistId -f onegitvault-bookmarks.json > vault.json\n")
        }
    }

    /**
     * Generates ready-to-run PowerShell commands to clone queued repositories on Windows.
     */
    fun buildDesktopHandoffPowerShell(repos: List<Repository>, personalGistId: String = ""): String = buildString {
        append("\$ErrorActionPreference = 'Stop'\n")
        append("New-Item -ItemType Directory -Force -Path ogv-handoff | Set-Location\n\n")
        repos.distinctBy { it.id }.forEach { r ->
            val cloneUrl = r.cloneUrl.ifBlank { "https://github.com/${r.fullName}.git" }
            append("Write-Host \"Cloning ${r.fullName}...\"\n")
            append("git clone \"$cloneUrl\"\n")
        }
        if (personalGistId.isNotBlank()) {
            append("\n# Optional: pull latest Vault JSON from your Secret Gist:\n")
            append("# gh gist view $personalGistId -f onegitvault-bookmarks.json | Out-File vault.json\n")
        }
    }

    fun extractRoomCodeFromDeepLink(rawInput: String?): String? {
        val raw = rawInput?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val ogvMatch = Regex("""(?:ogv://room/|https?://[^/]+/room/|ogv-room:v\d+:)\s*([A-Za-z0-9]{20,64})""", RegexOption.IGNORE_CASE)
            .find(raw)
        if (ogvMatch != null) return "ogv-room:v1:${ogvMatch.groupValues[1]}"
        val gistMatch = Regex("""gist\.github\.com/(?:[^/]+/)?([A-Za-z0-9]{20,64})""", RegexOption.IGNORE_CASE).find(raw)
        if (gistMatch != null) return "ogv-room:v1:${gistMatch.groupValues[1]}"
        return if (raw.matches(Regex("""^[A-Za-z0-9]{20,64}$"""))) "ogv-room:v1:$raw" else null
    }

    fun shortSignerFingerprint(sha256: String?): String {
        val clean = sha256?.trim().orEmpty()
        if (clean.length <= 16) return clean
        return "${clean.take(8)}…${clean.takeLast(8)}"
    }
}
