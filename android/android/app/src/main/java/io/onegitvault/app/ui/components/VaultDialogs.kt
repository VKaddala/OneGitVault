package io.onegitvault.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.onegitvault.app.data.*
import io.onegitvault.app.ui.theme.OgvColors

/**
 * Pure Compose Canvas QR code renderer (no heavy native scanner/ZXing dependency).
 */
@Composable
fun QrCodeMatrixView(
    data: String,
    modifier: Modifier = Modifier,
) {
    val matrix = remember(data) {
        runCatching { QrCodeUtil.encode(data) }.getOrNull()
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        if (matrix != null) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
            ) {
                val n = matrix.size
                val modSize = size.minDimension / n.toFloat()
                val offsetX = (size.width - modSize * n) / 2f
                val offsetY = (size.height - modSize * n) / 2f
                for (r in 0 until n) {
                    for (c in 0 until n) {
                        if (matrix[r][c]) {
                            drawRect(
                                color = Color(0xFF0D1117),
                                topLeft = Offset(offsetX + c * modSize, offsetY + r * modSize),
                                size = Size(modSize + 0.35f, modSize + 0.35f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pre-install APK Signer Certificate Fingerprint + Permission Diff Audit Dialog.
 */
@Composable
fun ApkSecurityAuditDialog(
    audit: ApkSecurityAudit,
    hasInstallPermission: Boolean = true,
    onConfirmInstall: () -> Unit,
    onDismiss: (deleteFile: Boolean) -> Unit,
) {
    val (statusTitle, statusDesc, statusColor, statusIcon) = when (audit.signerMatchStatus) {
        SignerMatchStatus.MATCHED -> Tuple4(
            "Signer Key Verified",
            "Matches your installed ${audit.appLabel} signing certificate.",
            OgvColors.Emerald,
            Icons.Rounded.VerifiedUser,
        )
        SignerMatchStatus.MISMATCH -> Tuple4(
            "Signing Certificate Mismatch",
            "Differs from installed ${audit.appLabel}. Android will block update unless existing app is uninstalled, or build may be from another signer.",
            MaterialTheme.colorScheme.error,
            Icons.Rounded.GppBad,
        )
        SignerMatchStatus.NEW_INSTALL -> Tuple4(
            "Fresh APK Installation",
            "Verified archive metadata & signing certificate fingerprint.",
            MaterialTheme.colorScheme.primary,
            Icons.Rounded.Security,
        )
        SignerMatchStatus.UNKNOWN -> Tuple4(
            "Certificate Unchecked",
            "Could not compare against existing package signature.",
            OgvColors.Amber,
            Icons.Rounded.Shield,
        )
    }

    AlertDialog(
        onDismissRequest = { onDismiss(false) },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(statusIcon, null, tint = statusColor)
                Text("APK Security Guard", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(audit.appLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            audit.packageName,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val verLine = when {
                            !audit.installedVersionName.isNullOrBlank() && audit.apkVersionName.isNotBlank() ->
                                "Upgrade: v${audit.installedVersionName} → v${audit.apkVersionName}"
                            audit.apkVersionName.isNotBlank() -> "Version: v${audit.apkVersionName}"
                            else -> "APK package ready"
                        }
                        Text(verLine, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = statusColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(statusTitle, style = MaterialTheme.typography.labelLarge, color = statusColor, fontWeight = FontWeight.Bold)
                        Text(statusDesc, style = MaterialTheme.typography.bodySmall)
                        if (!audit.apkSignerSha256.isNullOrBlank()) {
                            Text(
                                "Signer SHA-256: ${VaultUtils.shortSignerFingerprint(audit.apkSignerSha256)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (!hasInstallPermission) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = OgvColors.Amber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, OgvColors.Amber.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = OgvColors.Amber,
                                modifier = Modifier.size(18.dp).padding(top = 1.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Install Permission Needed Once",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = OgvColors.Amber,
                                )
                                Text(
                                    text = "Android requires allowing 'Install unknown apps' for OneGitVault before installing APKs directly. Tap 'Allow & Install' to enable it and resume automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                val isUpgrade = !audit.installedVersionName.isNullOrBlank()
                val sensitiveNew = audit.newPermissions.filter { it.isSensitive }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isUpgrade) {
                            if (audit.newPermissions.isEmpty()) "New Permissions Added: None (0 new permissions)"
                            else "New Permissions Added (${audit.newPermissions.size})"
                        } else {
                            "Declared Permissions (${audit.requestedPermissions.size})"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isUpgrade && sensitiveNew.isNotEmpty()) OgvColors.Amber else MaterialTheme.colorScheme.onSurface,
                    )
                    val shown = audit.newPermissions.take(10)
                    if (shown.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            shown.forEach { perm ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = if (perm.isSensitive) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircleOutline,
                                        contentDescription = null,
                                        tint = if (perm.isSensitive) OgvColors.Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        perm.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (perm.isSensitive) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                            }
                            if (audit.newPermissions.size > 10) {
                                Text(
                                    "+${audit.newPermissions.size - 10} more standard permissions",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmInstall,
                colors = if (audit.signerMatchStatus == SignerMatchStatus.MISMATCH && hasInstallPermission) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Icon(
                    imageVector = if (hasInstallPermission) Icons.Rounded.InstallMobile else Icons.Rounded.Security,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        !hasInstallPermission -> "Allow & Install"
                        audit.signerMatchStatus == SignerMatchStatus.MISMATCH -> "Install Anyway"
                        else -> "Install APK"
                    },
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { onDismiss(true) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete APK") }
                TextButton(onClick = { onDismiss(false) }) { Text("Cancel") }
            }
        },
    )
}

private data class Tuple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

/**
 * Commute-to-Laptop Handoff Dialog: batch clone script (Bash / PowerShell) + MCP config + QR handoff.
 */
@Composable
fun DesktopHandoffDialog(
    repos: List<Repository>,
    personalGistId: String,
    onClearQueue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var scriptKind by remember { mutableStateOf("bash") } // "bash" | "ps1" | "mcp"
    val scriptText = remember(repos, scriptKind, personalGistId) {
        when (scriptKind) {
            "ps1" -> VaultUtils.buildDesktopHandoffPowerShell(repos, personalGistId)
            "mcp" -> VaultUtils.generateCombinedMcpConfig(repos)
            else -> VaultUtils.buildDesktopHandoffBash(repos, personalGistId)
        }
    }
    val qrPayload = remember(repos, personalGistId) {
        when {
            personalGistId.isNotBlank() -> "https://gist.github.com/$personalGistId"
            repos.isNotEmpty() -> repos.first().htmlUrl
            else -> "https://github.com"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.LaptopMac, null, tint = MaterialTheme.colorScheme.primary)
                Text("Laptop Handoff (${repos.size})")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Take repos queued on your phone straight to your workstation terminal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    FilterChip(selected = scriptKind == "bash", onClick = { scriptKind = "bash" }, label = { Text("Bash (.sh)") })
                    FilterChip(selected = scriptKind == "ps1", onClick = { scriptKind = "ps1" }, label = { Text("PowerShell (.ps1)") })
                    FilterChip(selected = scriptKind == "mcp", onClick = { scriptKind = "mcp" }, label = { Text("mcp.json") })
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0D1117),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = scriptText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFFE2E8F0),
                        ),
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QrCodeMatrixView(
                        data = qrPayload,
                        modifier = Modifier.size(94.dp),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (personalGistId.isNotBlank()) "Scan for Synced Vault Gist" else "Scan for Top Queued Repo",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            qrPayload,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        ShareHelper.copyText(context, "Handoff Script", scriptText, "Copied script to clipboard!")
                    },
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }
                Button(
                    onClick = {
                        val fname = when (scriptKind) {
                            "ps1" -> "ogv-handoff.ps1"
                            "mcp" -> "mcp.json"
                            else -> "ogv-handoff.sh"
                        }
                        ShareHelper.shareGeneratedFile(context, fname, scriptText)
                    },
                ) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share File")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (repos.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            onClearQueue()
                            onDismiss()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Clear Queue") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}

/**
 * One-Tap Publish Folder / Vault as a Public GitHub Awesome-List Gist (or Export Markdown).
 */
@Composable
fun AwesomeListPublishDialog(
    initialTitle: String,
    repos: List<Repository>,
    annotations: Map<String, VaultAnnotation>,
    isSignedIn: Boolean,
    publishing: Boolean,
    publishedUrl: String?,
    onOpenAuth: () -> Unit,
    onPublishPublicGist: (title: String, subtitle: String, repos: List<Repository>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var titleDraft by remember(initialTitle) { mutableStateOf(initialTitle) }
    var subtitleDraft by remember { mutableStateOf("Curated open-source picks tracked with OneGitVault.") }
    val markdown = remember(titleDraft, subtitleDraft, repos, annotations) {
        VaultUtils.buildAwesomeListMarkdown(titleDraft, subtitleDraft, repos, annotations)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = OgvColors.Sky)
                Text("Publish Awesome-List")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    label = { Text("Awesome-List Title (${repos.size} repos)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = subtitleDraft,
                    onValueChange = { subtitleDraft = it },
                    label = { Text("Short Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!publishedUrl.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OgvColors.Emerald.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, OgvColors.Emerald.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = OgvColors.Emerald, modifier = Modifier.size(18.dp))
                            Text(
                                publishedUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = OgvColors.Emerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { ShareHelper.copyText(context, "Public Awesome-List", publishedUrl, "Copied Awesome-List Gist URL!") },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, "Copy URL", modifier = Modifier.size(15.dp))
                            }
                            IconButton(
                                onClick = { ShareHelper.openExternalUrl(context, publishedUrl) },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open Gist", modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = markdown.take(1_400),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 10,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { ShareHelper.copyText(context, "Awesome-List", markdown, "Copied Awesome-List Markdown!") },
                ) {
                    Text("Copy MD")
                }
                if (isSignedIn) {
                    Button(
                        onClick = { onPublishPublicGist(titleDraft, subtitleDraft, repos) },
                        enabled = !publishing && repos.isNotEmpty(),
                    ) {
                        Text(if (publishing) "Publishing..." else "Publish Gist")
                    }
                } else {
                    Button(onClick = onOpenAuth) {
                        Text("Sign In to Publish")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

/**
 * Installed-App Reverse Discovery Dialog: Finds upstream GitHub repos for apps already on the phone.
 */
@Composable
fun InstalledAppsDiscoveryDialog(
    matches: List<InstalledAppRepoMatch>,
    scanning: Boolean,
    onRescan: (deepGitHub: Boolean) -> Unit,
    onTrackSelected: (List<InstalledAppRepoMatch>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedPackages by remember(matches) {
        mutableStateOf<Set<String>>(
            matches.filter { it.repo != null && !it.isAlreadyTracked }
                .mapTo(LinkedHashSet()) { it.app.packageName },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AppShortcut, null, tint = MaterialTheme.colorScheme.primary)
                Text("Track Phone Apps")
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Scan installed FOSS & sideloaded apps on your device, map them to upstream GitHub repos, and watch releases in one tap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = { onRescan(true) },
                        enabled = !scanning,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.TravelExplore, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (scanning) "Searching GitHub..." else "Deep Match on GitHub", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (scanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(CircleShape))
                }
                Column(
                    modifier = Modifier
                        .heightIn(max = 310.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (matches.isEmpty() && !scanning) {
                        Text(
                            "No matched third-party apps found yet. Tap 'Deep Match on GitHub' to search installed apps online.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        matches.forEach { item ->
                            val hasRepo = item.repo != null
                            val isChecked = selectedPackages.contains(item.app.packageName)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    item.isAlreadyTracked -> OgvColors.Emerald.copy(alpha = 0.08f)
                                    isChecked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                    else -> MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isChecked) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = hasRepo && !item.isAlreadyTracked) {
                                        selectedPackages = if (isChecked) selectedPackages - item.app.packageName
                                        else selectedPackages + item.app.packageName
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (item.repo != null) {
                                        AsyncImage(
                                            model = item.repo.owner.avatarUrl.ifEmpty { "https://github.com/${item.repo.owner.login}.png?size=64" },
                                            contentDescription = null,
                                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Rounded.Android, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(item.app.appLabel, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                            if (item.app.isSideloaded) {
                                                Surface(color = OgvColors.Amber.copy(alpha = 0.16f), shape = RoundedCornerShape(4.dp)) {
                                                    Text("Sideloaded", style = MaterialTheme.typography.labelSmall, color = OgvColors.Amber, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                                                }
                                            }
                                        }
                                        Text(
                                            text = when {
                                                item.isAlreadyTracked -> "Already watched · ${item.repo?.fullName}"
                                                item.repo != null -> "${item.repo.fullName} · installed v${item.app.versionName.ifBlank { "?" }}"
                                                else -> "${item.app.packageName} (unmatched locally)"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (item.isAlreadyTracked) OgvColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (hasRepo && !item.isAlreadyTracked) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { c ->
                                                selectedPackages = if (c) selectedPackages + item.app.packageName else selectedPackages - item.app.packageName
                                            },
                                        )
                                    } else if (item.isAlreadyTracked) {
                                        Icon(Icons.Rounded.CheckCircle, null, tint = OgvColors.Emerald, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val picked = matches.filter { it.repo != null && !it.isAlreadyTracked && selectedPackages.contains(it.app.packageName) }
            Button(
                onClick = {
                    onTrackSelected(picked)
                    onDismiss()
                },
                enabled = picked.isNotEmpty(),
            ) {
                Text("Track Selected (${picked.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun ApkDownloadProgressCard(
    downloadState: ApkDownloadState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val downloadedMb = downloadState.downloadedBytes / (1024.0 * 1024.0)
    val totalMb = downloadState.totalBytes / (1024.0 * 1024.0)
    val fraction = if (downloadState.totalBytes > 0L) {
        (downloadState.downloadedBytes.toFloat() / downloadState.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        -1f
    }
    val pct = if (fraction >= 0f) (fraction * 100f).toInt().coerceIn(0, 100) else -1
    val isVerifying = downloadState.statusText.contains("Verif", ignoreCase = true) ||
        downloadState.statusText.contains("Saving", ignoreCase = true)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (isVerifying) Icons.Rounded.VerifiedUser else Icons.Rounded.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = downloadState.filename.ifBlank { "Downloading APK..." },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = when {
                        isVerifying -> downloadState.statusText
                        pct >= 0 -> String.format(
                            java.util.Locale.US,
                            "%.1f / %.1f MB (%d%%) • %s",
                            downloadedMb,
                            totalMb,
                            pct,
                            downloadState.statusText.ifBlank { "Direct stream" },
                        )
                        downloadState.downloadedBytes > 0L -> String.format(
                            java.util.Locale.US,
                            "%.1f MB downloaded • %s",
                            downloadedMb,
                            downloadState.statusText.ifBlank { "Direct stream" },
                        )
                        else -> downloadState.statusText.ifBlank { "Connecting..." }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel download",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            if (fraction >= 0f && !isVerifying) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                )
            }
        }
    }
}

@Composable
fun AppUpdateReadyDialog(
    updateInfo: AppUpdateInfo,
    onDownloadAndInstall: () -> Unit,
    onOpenGitHub: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = OgvColors.Emerald,
            )
        },
        title = {
            Text(
                text = "Update v${updateInfo.latestVersion} Ready",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OgvColors.Emerald.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, OgvColors.Emerald.copy(alpha = 0.35f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Installed: v${updateInfo.currentVersion}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Latest: v${updateInfo.latestVersion}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = OgvColors.Emerald,
                        )
                    }
                }
                if (updateInfo.releaseBody.isNotBlank()) {
                    Text(
                        text = updateInfo.releaseBody.trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "A newer release of OneGitVault is available on GitHub Releases. Downloads save directly to your Downloads folder and verify before installing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onDownloadAndInstall()
                },
            ) {
                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (!updateInfo.apkDownloadUrl.isNullOrBlank()) "Download & Install" else "View Release")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onOpenGitHub) {
                    Text("GitHub")
                }
                TextButton(onClick = onDismiss) {
                    Text("Later")
                }
            }
        },
    )
}
