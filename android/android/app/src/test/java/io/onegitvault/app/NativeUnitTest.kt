package io.onegitvault.app

import io.onegitvault.app.data.ApkInstaller
import io.onegitvault.app.data.QrCodeUtil
import io.onegitvault.app.data.ReleaseAsset
import io.onegitvault.app.data.ReleaseVersionStatus
import io.onegitvault.app.data.RepoOwner
import io.onegitvault.app.data.Repository
import io.onegitvault.app.data.VaultAnnotation
import io.onegitvault.app.data.VaultBackupBundle
import io.onegitvault.app.data.VaultFolder
import io.onegitvault.app.data.VaultUtils
import io.onegitvault.app.ui.VaultBatchOps
import io.onegitvault.app.ui.components.MdBlock
import io.onegitvault.app.ui.components.parseMarkdownBlocks
import io.onegitvault.app.ui.components.resolveGitHubMediaUrl
import io.onegitvault.app.ui.theme.formatCompactCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeUnitTest {

    @Test
    fun trustedApkUrlsAreEnforced() {
        assertTrue(ApkInstaller.isTrustedDownloadUrl("https://github.com/TeamNewPipe/NewPipe/releases/download/v0.27.2/NewPipe.apk"))
        assertTrue(ApkInstaller.isTrustedDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset-2e65be/app.apk"))
        assertFalse(ApkInstaller.isTrustedDownloadUrl("http://github.com/evil/app.apk"))
        assertFalse(ApkInstaller.isTrustedDownloadUrl("https://evil.example.com/NewPipe.apk"))
    }

    @Test
    fun apkFilenameSanitizerStripsPathTraversal() {
        assertEquals("app.apk", ApkInstaller.sanitizeApkFilename("../../etc/app.apk"))
        assertEquals("my_build.apk", ApkInstaller.sanitizeApkFilename("my build"))
    }

    @Test
    fun compactStarFormattingIsReadable() {
        assertEquals("420", formatCompactCount(420))
        assertEquals("1.5k", formatCompactCount(1500))
        assertEquals("1.2M", formatCompactCount(1_200_000))
    }

    @Test
    fun markdownRendererResolvesGitHubMediaAndBlocksCleanly() {
        assertEquals(
            "https://raw.githubusercontent.com/VKaddala/OneGitVault/main/docs/shot.png",
            resolveGitHubMediaUrl("./docs/shot.png", "VKaddala/OneGitVault", "main"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/TeamNewPipe/NewPipe/dev/assets/hero.jpg",
            resolveGitHubMediaUrl("https://github.com/TeamNewPipe/NewPipe/blob/dev/assets/hero.jpg?raw=true", "TeamNewPipe/NewPipe", "dev"),
        )

        val md = """
            <a href="https://flutter.dev/"><h1 align="center">
              <img src="https://flutter.dev/logo.png" />
            </h1></a>

            [![Build Status](https://img.shields.io/badge/build-pass-green)](https://ci.example.com)
            [![Discord badge][]][Discord instructions]

            [Discord badge]: https://img.shields.io/discord/608014603317936148?logo=discord
            [Discord instructions]: https://github.com/flutter/flutter/blob/master/docs/contributing/Chat.md

            # OneGitVault

            ![shot](./fastlane/shot.png)

            > Native Kotlin & Rust GitHub client

            - Fast discovery
            - Shared watch rooms

            ```kotlin
            val ok = true
            ```
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md, "VKaddala/OneGitVault", "main")
        assertFalse(blocks.any { it is MdBlock.Paragraph && it.text.contains("<a ") })
        assertFalse(blocks.any { it is MdBlock.Paragraph && it.text.contains("[](https://") })
        assertTrue(blocks.any { it is MdBlock.Heading && it.level == 1 && it.text == "OneGitVault" })
        assertTrue(blocks.any { it is MdBlock.ImageBlock && it.url.endsWith("/main/fastlane/shot.png") })
        assertTrue(blocks.any { it is MdBlock.Quote })
        assertTrue(blocks.any { it is MdBlock.BulletItem })
        assertTrue(blocks.any { it is MdBlock.CodeBlock && it.language == "kotlin" })

        val rustdeskMd = """
            ## Screenshots

            ![shot1](https://github.com/rustdesk/rustdesk/assets/71636191/1111-2222) ![shot2](https://user-images.githubusercontent.com/123/456.png)
            <img alt="logo" src="./logo.svg" width="120" />

            | Desktop | Mobile |
            | --- | --- |
            | ![d](docs/desk.png) | ![m](docs/mob.png) |
        """.trimIndent()
        val rdBlocks = parseMarkdownBlocks(rustdeskMd, "rustdesk/rustdesk", "master")
        assertTrue(rdBlocks.any { it is MdBlock.ImageBlock && it.url == "https://github.com/rustdesk/rustdesk/assets/71636191/1111-2222" })
        assertTrue(rdBlocks.any { it is MdBlock.ImageBlock && it.url == "https://user-images.githubusercontent.com/123/456.png" })
        assertTrue(rdBlocks.any { it is MdBlock.ImageBlock && it.url == "https://raw.githubusercontent.com/rustdesk/rustdesk/master/logo.svg" })
        assertTrue(rdBlocks.any { it is MdBlock.ImageBlock && it.url == "https://raw.githubusercontent.com/rustdesk/rustdesk/master/docs/desk.png" })
        assertTrue(rdBlocks.any { it is MdBlock.ImageBlock && it.url == "https://raw.githubusercontent.com/rustdesk/rustdesk/master/docs/mob.png" })
    }

    @Test
    fun mobileAssetCompatibilityFiltersNonMobileAndWrongAbi() {
        val arm64Device = listOf("arm64-v8a", "armeabi-v7a")
        val arm64OnlyDevice = listOf("arm64-v8a")

        val winExe = ApkInstaller.detectMobileAsset("rustdesk-1.3.2-x86_64.exe", supportedAbis = arm64Device)
        assertFalse(winExe.isCompatible)
        assertFalse(winExe.isAndroidPackage)
        assertEquals("Windows", winExe.statusBadge)

        val macDmg = ApkInstaller.detectMobileAsset("app-1.0.dmg", supportedAbis = arm64Device)
        assertFalse(macDmg.isCompatible)
        assertEquals("macOS", macDmg.statusBadge)

        val linuxDeb = ApkInstaller.detectMobileAsset("app-1.0-amd64.deb", supportedAbis = arm64Device)
        assertFalse(linuxDeb.isCompatible)
        assertEquals("Linux", linuxDeb.statusBadge)

        val checksum = ApkInstaller.detectMobileAsset("NewPipe.apk.sha256", supportedAbis = arm64Device)
        assertFalse(checksum.isCompatible)
        assertEquals("Checksum", checksum.statusBadge)

        val playBundle = ApkInstaller.detectMobileAsset("app-release.aab", supportedAbis = arm64Device)
        assertTrue(playBundle.isAndroidPackage)
        assertFalse(playBundle.isCompatible)
        assertEquals("Play Bundle", playBundle.statusBadge)

        val x86Apk = ApkInstaller.detectMobileAsset("app-x86_64-release.apk", supportedAbis = arm64Device)
        assertTrue(x86Apk.isAndroidPackage)
        assertFalse(x86Apk.isCompatible)
        assertEquals("x86_64 Only", x86Apk.statusBadge)

        val armv7OnArm64Only = ApkInstaller.detectMobileAsset("app-armeabi-v7a-release.apk", supportedAbis = arm64OnlyDevice)
        assertFalse(armv7OnArm64Only.isCompatible)
        assertEquals("armeabi-v7a Only", armv7OnArm64Only.statusBadge)

        val arm64Apk = ApkInstaller.detectMobileAsset("Seal-1.12.4-arm64-v8a-release.apk", supportedAbis = arm64Device)
        assertTrue(arm64Apk.isCompatible)
        assertEquals("arm64-v8a", arm64Apk.statusBadge)

        val universalApk = ApkInstaller.detectMobileAsset("termux-universal.apk", supportedAbis = arm64OnlyDevice)
        assertTrue(universalApk.isCompatible)
        assertEquals("Universal APK", universalApk.statusBadge)

        val assets = listOf(
            ReleaseAsset(id = 1, name = "tool-win64.exe", browserDownloadUrl = "https://github.com/a/b/releases/download/v1/tool-win64.exe"),
            ReleaseAsset(id = 2, name = "tool-x86_64.apk", browserDownloadUrl = "https://github.com/a/b/releases/download/v1/tool-x86_64.apk"),
            ReleaseAsset(id = 3, name = "tool-universal.apk", browserDownloadUrl = "https://github.com/a/b/releases/download/v1/tool-universal.apk"),
            ReleaseAsset(id = 4, name = "tool-arm64-v8a.apk", browserDownloadUrl = "https://github.com/a/b/releases/download/v1/tool-arm64-v8a.apk"),
        )
        val best = ApkInstaller.pickBestMobileApk(assets, arm64Device)
        assertEquals("tool-arm64-v8a.apk", best?.name)

        val desktopOnlyBest = ApkInstaller.pickBestMobileApk(listOf(assets[0], assets[1]), arm64Device)
        assertEquals(null, desktopOnlyBest)
    }

    @Test
    fun markdownRendererSurvivesHugeHtmlCommentsAndUnclosedBracketsWithoutStackOverflow() {
        val hugeComment = "<!-- ALL-CONTRIBUTORS-LIST:START\n" +
            "| a | b |\n".repeat(1_800) +
            "-->\n"
        val messyTranslatedMd = buildString {
            append(hugeComment)
            append("<a href=\"https://example.com\">" + "Very long nested label ".repeat(150) + "</a>\n\n")
            append("# Title after comment\n\n")
            append("[Unclosed link with [nested [brackets and lots of words ".repeat(40))
            append("\n\nNormal trailing paragraph with [working link](https://github.com/VKaddala/OneGitVault) and **bold** text.")
        }

        val blocks = parseMarkdownBlocks(messyTranslatedMd, "VKaddala/OneGitVault", "main")
        assertTrue(blocks.any { it is MdBlock.Heading && it.text == "Title after comment" })
        assertTrue(blocks.any { it is MdBlock.Paragraph && it.text.contains("working link") })
    }

    @Test
    fun vaultBatchOperationsMoveAndUnbookmarkCleanly() {
        val repos = listOf(
            Repository(id = 1L, name = "one", fullName = "a/one"),
            Repository(id = 2L, name = "two", fullName = "a/two"),
            Repository(id = 3L, name = "three", fullName = "a/three"),
        )
        val folders = listOf(
            VaultFolder(id = "f1", name = "AI", repoIds = listOf(1L, 2L)),
            VaultFolder(id = "f2", name = "Android", repoIds = listOf(2L, 3L)),
        )

        // Move [1L, 2L] from f1 to f2 -> removed from f1, merged without duplicates into f2
        val movedFolders = VaultBatchOps.moveToFolder(
            folders = folders,
            repoIds = setOf(1L, 2L),
            targetFolderId = "f2",
            sourceFolderId = "f1",
        )
        assertEquals(emptyList<Long>(), movedFolders[0].repoIds)
        assertEquals(listOf(2L, 3L, 1L), movedFolders[1].repoIds)

        // Same-folder move is idempotent and does not strip repoIds
        val sameFolderMoved = VaultBatchOps.moveToFolder(
            folders = movedFolders,
            repoIds = setOf(2L),
            targetFolderId = "f2",
            sourceFolderId = "f2",
        )
        assertEquals(listOf(2L, 3L, 1L), sameFolderMoved[1].repoIds)

        // Removing from a single folder leaves bookmark list intact while trimming folder memberships
        val removedFromFolder = VaultBatchOps.removeFromFolder(
            folders = movedFolders,
            repoIds = setOf(1L, 3L),
            folderId = "f2",
        )
        assertEquals(listOf(2L), removedFromFolder[1].repoIds)

        // Batch unbookmark removes repos from bookmarks AND strips deleted IDs from all folders
        val (remainingRepos, cleanedFolders) = VaultBatchOps.removeBookmarks(
            bookmarks = repos,
            folders = movedFolders,
            repoIds = setOf(2L, 3L),
        )
        assertEquals(listOf(1L), remainingRepos.map { it.id })
        assertEquals(listOf(1L), cleanedFolders[1].repoIds)
    }

    @Test
    fun vaultUtilsHandlesLinksVersionsSearchBackupAndMcpConfig() {
        // GitHub link & share-sheet extractor
        assertEquals(
            "TeamNewPipe/NewPipe",
            VaultUtils.extractGitHubRepoSlug("Check this out: https://github.com/TeamNewPipe/NewPipe/releases/tag/v0.27.2"),
        )
        assertEquals(
            "VKaddala/OneGitVault",
            VaultUtils.extractGitHubRepoSlug("https://github.com/VKaddala/OneGitVault.git"),
        )
        assertEquals("rustdesk/rustdesk", VaultUtils.extractGitHubRepoSlug("rustdesk/rustdesk"))
        assertEquals(null, VaultUtils.extractGitHubRepoSlug("https://github.com/settings/tokens"))
        assertEquals(null, VaultUtils.extractGitHubRepoSlug("https://github.com/trending/kotlin"))

        // Installed app version vs latest release tag comparison
        assertEquals(
            ReleaseVersionStatus.UPDATE_AVAILABLE,
            VaultUtils.compareReleaseVersions("0.27.1", "v0.27.2"),
        )
        assertEquals(
            ReleaseVersionStatus.UP_TO_DATE,
            VaultUtils.compareReleaseVersions("2.0.2", "v2.0.2"),
        )
        assertEquals(
            ReleaseVersionStatus.AHEAD,
            VaultUtils.compareReleaseVersions("2.1.0", "v2.0.9"),
        )

        // Vault in-app search across notes & #tags + folder management
        val r1 = Repository(
            id = 10L,
            name = "fastmcp",
            fullName = "jlowin/fastmcp",
            description = "Fast Pythonic MCP builder",
            htmlUrl = "https://github.com/jlowin/fastmcp",
            stargazersCount = 12_500,
            language = "Python",
            owner = RepoOwner(login = "jlowin"),
        )
        val r2 = Repository(
            id = 11L,
            name = "context7",
            fullName = "upstash/context7",
            description = "Up-to-date docs MCP server",
            htmlUrl = "https://github.com/upstash/context7",
            stargazersCount = 18_200,
            language = "TypeScript",
            owner = RepoOwner(login = "upstash"),
        )
        val ann1 = VaultAnnotation(note = "Great for agent backends", tags = listOf("mcp", "python"))
        assertTrue(VaultUtils.matchesVaultQuery(r1, ann1, "#mcp backend"))
        assertFalse(VaultUtils.matchesVaultQuery(r1, ann1, "#android"))

        val f = VaultFolder(id = "f1", name = "MCP Tools", repoIds = listOf(10L))
        val renamed = VaultUtils.renameFolder(listOf(f), "f1", "AI Stack")
        assertEquals("AI Stack", renamed.first().name)
        assertTrue(VaultUtils.deleteFolder(renamed, "f1").isEmpty())

        // Combined mcp.json generation
        val mcpJson = VaultUtils.generateCombinedMcpConfig(listOf(r1, r2))
        assertTrue(mcpJson.contains("\"mcpServers\""))
        assertTrue(mcpJson.contains("\"fastmcp\""))
        assertTrue(mcpJson.contains("\"uvx\""))
        assertTrue(mcpJson.contains("\"context7\""))
        assertTrue(mcpJson.contains("\"npx\""))

        // Backup merge & markdown export
        val backup = VaultBackupBundle(
            bookmarks = listOf(r2),
            folders = listOf(VaultFolder(id = "b1", name = "AI Stack", repoIds = listOf(11L))),
            annotations = mapOf("11" to VaultAnnotation(note = "Docs lookup", tags = listOf("docs"))),
        )
        val (mergedBms, mergedFds, mergedAnns) = VaultUtils.mergeBackupBundle(
            currentBookmarks = listOf(r1),
            currentFolders = renamed,
            currentAnnotations = mapOf("10" to ann1),
            backup = backup,
        )
        assertEquals(2, mergedBms.size)
        assertEquals(1, mergedFds.size)
        assertEquals(listOf(10L, 11L), mergedFds.first().repoIds)
        assertTrue(mergedAnns.containsKey("11"))

        val md = VaultUtils.exportVaultAsMarkdown(mergedBms, mergedFds, mergedAnns)
        assertTrue(md.contains("## AI Stack"))
        assertTrue(md.contains("jlowin/fastmcp"))
        assertTrue(md.contains("Docs lookup"))
    }

    @Test
    fun highImpactHelpersQrAwesomeDesktopAndPackageLookupWork() {
        // Known FOSS package reverse discovery
        assertEquals("TeamNewPipe/NewPipe", VaultUtils.knownGitHubSlugForPackage("org.schabi.newpipe"))
        assertEquals("localsend/localsend", VaultUtils.knownGitHubSlugForPackage("org.localsend.localsend_app"))
        assertEquals(null, VaultUtils.knownGitHubSlugForPackage("com.unknown.random.app"))

        // Deep-link extraction across ogv://room/, URL, ogv-room:v1:, and Gist URL
        val gid = "a1b2c3d4e5f678901234567890abcdef"
        assertEquals("ogv-room:v1:$gid", VaultUtils.extractRoomCodeFromDeepLink("ogv://room/$gid"))
        assertEquals("ogv-room:v1:$gid", VaultUtils.extractRoomCodeFromDeepLink("https://onegitvault.app/room/$gid"))
        assertEquals("ogv-room:v1:$gid", VaultUtils.extractRoomCodeFromDeepLink("https://gist.github.com/alice/$gid"))
        assertEquals(null, VaultUtils.extractRoomCodeFromDeepLink("https://evil.example/room/short"))

        // Awesome-List & Desktop Handoff generators
        val repo = Repository(
            id = 42L,
            name = "NewPipe",
            fullName = "TeamNewPipe/NewPipe",
            description = "Libre streaming app",
            htmlUrl = "https://github.com/TeamNewPipe/NewPipe",
            cloneUrl = "https://github.com/TeamNewPipe/NewPipe.git",
            stargazersCount = 31_000,
            language = "Java",
        )
        val anns = mapOf("42" to VaultAnnotation(note = "Best YouTube client", tags = listOf("media", "apk")))
        val awesomeMd = VaultUtils.buildAwesomeListMarkdown("Android Media", "Daily drivers", listOf(repo), anns)
        assertTrue(awesomeMd.contains("# Awesome Android Media"))
        assertTrue(awesomeMd.contains("TeamNewPipe/NewPipe"))
        assertTrue(awesomeMd.contains("Best YouTube client"))
        assertTrue(awesomeMd.contains("`#media`"))

        val bash = VaultUtils.buildDesktopHandoffBash(listOf(repo), gid)
        assertTrue(bash.contains("git clone \"https://github.com/TeamNewPipe/NewPipe.git\""))
        assertTrue(bash.contains(gid))

        val ps1 = VaultUtils.buildDesktopHandoffPowerShell(listOf(repo), gid)
        assertTrue(ps1.contains("git clone \"https://github.com/TeamNewPipe/NewPipe.git\""))
        assertTrue(ps1.contains("Out-File vault.json"))

        // Signer fingerprint formatter
        assertEquals("ab12cd34…89ef0123", VaultUtils.shortSignerFingerprint("ab12cd34567890123456789089ef0123"))

        // Dependency-free QR Code encoder checks (Version 4 = 33x33 for 43-byte ogv://room/<gid>)
        val matrix = QrCodeUtil.encode("ogv://room/$gid")
        assertEquals(33, matrix.size)
        // Finder pattern centers & outer border dark + separator light checks + dark module (size - 8, 8)
        assertTrue(matrix[0][0])
        assertTrue(matrix[3][3])
        assertFalse(matrix[1][1])
        assertTrue(matrix[matrix.size - 8][8])
    }

    @Test
    fun vaultSearchIntelligentCompoundMatchingWorks() {
        val repo = Repository(
            id = 99L,
            name = "CapCraft",
            fullName = "vkaddala/CapCraft",
            description = "Fast screen capture utility",
            language = "Kotlin",
        )
        val ann = VaultAnnotation(note = "Screen recorder", tags = listOf("utility"))
        assertTrue(VaultUtils.matchesVaultQuery(repo, ann, "cap craft"))
        assertTrue(VaultUtils.matchesVaultQuery(repo, ann, "capcraft"))
        assertTrue(VaultUtils.matchesVaultQuery(repo, ann, "cap-craft"))
        assertFalse(VaultUtils.matchesVaultQuery(repo, ann, "nonexistent xyz"))
    }
}
