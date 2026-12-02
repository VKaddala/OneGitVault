package io.onegitvault.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.onegitvault.app.data.DeviceCodeSession
import io.onegitvault.app.data.GitHubUserProfile
import io.onegitvault.app.data.RateLimitInfo
import io.onegitvault.app.data.ShareHelper
import io.onegitvault.app.ui.theme.OgvColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubAuthScreen(
    isSignedIn: Boolean,
    user: GitHubUserProfile?,
    rateLimit: RateLimitInfo,
    oauthClientId: String,
    deviceSession: DeviceCodeSession?,
    authStatusMsg: String,
    onSavePat: (String) -> Unit,
    onStartDeviceFlow: (String) -> Unit,
    onSignOut: () -> Unit,
    onRefreshQuota: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Classic PAT, 1 = OAuth Device Flow
    var patInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var clientIdInput by remember(oauthClientId) { mutableStateOf(oauthClientId) }

    BackHandler { onClose() }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                    },
                    title = { Text("GitHub Account & Quota", fontWeight = FontWeight.Bold) },
                    actions = {
                        if (isSignedIn) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = OgvColors.Emerald.copy(alpha = 0.16f),
                                modifier = Modifier.padding(end = 8.dp),
                            ) {
                                Text(
                                    "5,000 req/hr",
                                    color = OgvColors.Emerald,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        IconButton(onClick = onRefreshQuota) {
                            Icon(Icons.Rounded.Refresh, "Refresh Quota")
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // ─── Account Status & Live Quota Card ───
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (isSignedIn && user?.avatarUrl != null) {
                                AsyncImage(
                                    model = user.avatarUrl,
                                    contentDescription = user.login,
                                    modifier = Modifier.size(56.dp).clip(CircleShape),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isSignedIn) "@${user?.login ?: "GitHub Authenticated"}" else "Not Connected (Guest Mode)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (isSignedIn) "Encrypted inside Android Hardware Keystore (AES-256-GCM)" else "Public API limited to 60 req/hr & no Gist sync",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        val coreRatio = if (rateLimit.coreLimit > 0) (rateLimit.coreRemaining.toFloat() / rateLimit.coreLimit.toFloat()).coerceIn(0f, 1f) else 0f
                        val searchRatio = if (rateLimit.searchLimit > 0) (rateLimit.searchRemaining.toFloat() / rateLimit.searchLimit.toFloat()).coerceIn(0f, 1f) else 0f

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("REST / GraphQL Quota", style = MaterialTheme.typography.labelMedium)
                                Text("${rateLimit.coreRemaining} / ${rateLimit.coreLimit}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            LinearProgressIndicator(progress = { coreRatio }, modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape))
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Search Quota", style = MaterialTheme.typography.labelMedium)
                                Text("${rateLimit.searchRemaining} / ${rateLimit.searchLimit}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            LinearProgressIndicator(
                                progress = { searchRatio },
                                color = OgvColors.Sky,
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                            )
                        }

                        if (isSignedIn) {
                            OutlinedButton(
                                onClick = onSignOut,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Disconnect & Wipe Stored Token")
                            }
                        }
                    }
                }

                // ─── Auth Method Switch ───
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = modeTab == 0,
                        onClick = { modeTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        icon = { Icon(Icons.Rounded.VpnKey, null, modifier = Modifier.size(16.dp)) },
                    ) { Text("Classic Token (PAT)") }
                    SegmentedButton(
                        selected = modeTab == 1,
                        onClick = { modeTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        icon = { Icon(Icons.Rounded.Devices, null, modifier = Modifier.size(16.dp)) },
                    ) { Text("OAuth Device Flow") }
                }

                if (modeTab == 0) {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("1. Generate Pre-Configured Token", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Tapping below opens GitHub with public_repo and gist scopes already ticked for Star, Watch, Vault Sync, and Friends Co-Watch Rooms.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(
                                onClick = {
                                    ShareHelper.openExternalUrl(
                                        context,
                                        "https://github.com/settings/tokens/new?description=OneGitVault-Android&scopes=public_repo,gist",
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Open GitHub Token Generator")
                            }

                            HorizontalDivider()
                            Text("2. Paste & Save Token Securely", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                value = patInput,
                                onValueChange = { patInput = it },
                                label = { Text("Personal Access Token (ghp_... or github_pat_...)") },
                                singleLine = true,
                                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    Row {
                                        IconButton(onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty().trim()
                                            if (clip.isNotEmpty()) patInput = clip
                                        }) {
                                            Icon(Icons.Rounded.ContentPaste, "Paste from clipboard")
                                        }
                                        IconButton(onClick = { showToken = !showToken }) {
                                            Icon(if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Toggle visibility")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = { onSavePat(patInput) },
                                enabled = patInput.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Encrypt & Save to Hardware Keystore")
                            }
                        }
                    }
                } else {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("GitHub OAuth Device Flow", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Enter your GitHub OAuth App Client ID (with Device Flow enabled) to authorize without handling raw tokens.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                value = clientIdInput,
                                onValueChange = { clientIdInput = it },
                                label = { Text("OAuth Client ID (e.g. Ov23li...)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (deviceSession != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    shape = MaterialTheme.shapes.large,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("One-Time Verification Code", style = MaterialTheme.typography.labelMedium)
                                        Text(deviceSession.userCode, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                                        Button(
                                            onClick = {
                                                ShareHelper.copyText(context, "GitHub Code", deviceSession.userCode, "Copied ${deviceSession.userCode}")
                                                ShareHelper.openExternalUrl(context, deviceSession.verificationUri)
                                            },
                                        ) {
                                            Text("Copy Code & Open GitHub")
                                        }
                                    }
                                }
                            } else {
                                Button(
                                    onClick = { onStartDeviceFlow(clientIdInput) },
                                    enabled = clientIdInput.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Generate 8-Digit Login Code")
                                }
                            }
                        }
                    }
                }

                if (authStatusMsg.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(authStatusMsg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
