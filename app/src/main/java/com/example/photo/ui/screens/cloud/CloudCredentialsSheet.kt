package com.example.photo.ui.screens.cloud

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.cloud.GoogleAccountTokenVault
import com.example.photo.ui.theme.LocalAppColors

/**
 * Single numbered step specification in the Google Auth Platform setup walkthrough.
 */
data class CloudSetupStepSpec(
    val stepNumber: Int,
    val title: String,
    val consolePath: String,
    val body: String,
    val actionLabel: String? = null,
    val actionUrl: String? = null
)

object CloudSetupGuideCatalog {
    const val GOOGLE_CLOUD_CONSOLE_URL = "https://console.cloud.google.com/"

    val steps: List<CloudSetupStepSpec> = listOf(
        CloudSetupStepSpec(
            stepNumber = 1,
            title = "Create Google Cloud Project",
            consolePath = "console.cloud.google.com",
            body = "Open console.cloud.google.com, click the project selector at the top, and create a New Project (e.g., My Glimpse Cloud).",
            actionLabel = "Open Console ↗",
            actionUrl = GOOGLE_CLOUD_CONSOLE_URL
        ),
        CloudSetupStepSpec(
            stepNumber = 2,
            title = "Enable Google Photos Picker API",
            consolePath = "APIs & Services → Library",
            body = "Go to APIs & Services → Library, search for \"Google Photos Picker API\" (plus \"Google Drive API\" for Drive sync), and click Enable."
        ),
        CloudSetupStepSpec(
            stepNumber = 3,
            title = "Configure OAuth Branding",
            consolePath = "Google Auth Platform → Branding",
            body = "Open Google Auth Platform → Branding, enter an App Name (Glimpse), select your User Support Email, add Developer Contact Email, and click Save."
        ),
        CloudSetupStepSpec(
            stepNumber = 4,
            title = "Configure Audience & Add Test Users",
            consolePath = "Google Auth Platform → Audience",
            body = "Go to Google Auth Platform → Audience, set User Type to External, then under Test users click + Add users and add every Gmail address you plan to connect."
        ),
        CloudSetupStepSpec(
            stepNumber = 5,
            title = "Add Data Access Scopes",
            consolePath = "Google Auth Platform → Data Access",
            body = "Open Google Auth Platform → Data Access → Add or remove scopes, select the photospicker.mediaitems.readonly scope (and drive.readonly if enabled), and click Update → Save."
        ),
        CloudSetupStepSpec(
            stepNumber = 6,
            title = "Create OAuth 2.0 Client ID (Android)",
            consolePath = "Google Auth Platform → Clients",
            body = "Go to Google Auth Platform → Clients → + Create client, choose Android as Application Type, paste the Package Name (com.example.photo) and SHA-1 Fingerprint copied above, and click Create."
        ),
        CloudSetupStepSpec(
            stepNumber = 7,
            title = "Paste Client ID & Verify",
            consolePath = "Glimpse → Paste Credentials",
            body = "Copy the generated OAuth 2.0 Client ID (*.apps.googleusercontent.com), paste it into the Google Cloud OAuth Client ID box above, and tap Verify & Save."
        )
    )
}

/**
 * BYOK (Bring Your Own Key) Google Cloud OAuth Client ID & API Key setup sheet
 * with one-tap SHA-1 / Package Name copy helpers and complete 7-step Google Auth Platform guide.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudCredentialsSheet(
    initialClientId: String?,
    driveSyncEnabled: Boolean = true,
    onToggleDriveSync: (Boolean) -> Unit = {},
    driveAutoBackupEnabled: Boolean = false,
    onToggleDriveAutoBackup: (Boolean) -> Unit = {},
    onSaveCredentials: (clientId: String) -> Boolean,
    onClearCredentials: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val sheetBg = if (isDark) Color(0xF50B0B0E) else Color.White
    val cardBg = if (isDark) Color(0xFF141418) else Color(0xFFF4F5F7)
    val cardBorder = if (isDark) Color(0x28FFFFFF) else Color(0x18000000)

    var clientIdInput by remember(initialClientId) { mutableStateOf(initialClientId.orEmpty()) }
    var includeDriveToggle by remember(driveSyncEnabled) { mutableStateOf(driveSyncEnabled) }
    var autoBackupDriveToggle by remember(driveAutoBackupEnabled) { mutableStateOf(driveAutoBackupEnabled) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val packageName = context.packageName
    val sha1Fingerprint = remember(context) { GoogleAccountTokenVault.readAppSha1Fingerprint(context) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    fun copyToClipboard(label: String, text: String) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(sheetShape)
                .background(sheetBg)
                .border(1.dp, colors.border, sheetShape)
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.textSecondary.copy(alpha = 0.35f))
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(cardBg)
                        .border(1.dp, cardBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Key, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cloud API & OAuth Credentials",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    val isConfigured = GoogleAccountTokenVault.isValidOAuthClientId(initialClientId)
                    Text(
                        text = if (isConfigured) "Configured • Ready" else "Setup Required",
                        color = if (isConfigured) Color(0xFF22C55E) else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Paste Credentials Box
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Paste Credentials",
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )

                OutlinedTextField(
                    value = clientIdInput,
                    onValueChange = {
                        clientIdInput = it
                        validationError = null
                    },
                    label = { Text("Google Cloud OAuth Client ID") },
                    placeholder = { Text("Paste *.apps.googleusercontent.com Client ID", fontSize = 12.sp) },
                    singleLine = true,
                    trailingIcon = {
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim().orEmpty()
                                if (clip.isNotEmpty()) {
                                    clientIdInput = clip
                                    validationError = null
                                } else {
                                    Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Paste", fontSize = 12.sp)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.textPrimary,
                        unfocusedBorderColor = cardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError!!,
                        color = Color(0xFFEF4444),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Package Name + Auto SHA-1 Fingerprint Copy Rows
                CopyInfoRow(
                    label = "Package Name",
                    value = packageName,
                    onCopy = { copyToClipboard("Package Name", packageName) }
                )
                CopyInfoRow(
                    label = "SHA-1 Fingerprint",
                    value = sha1Fingerprint,
                    onCopy = { copyToClipboard("SHA-1 Fingerprint", sha1Fingerprint) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!initialClientId.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                onClearCredentials()
                                clientIdInput = ""
                                Toast.makeText(context, "Cleared custom credentials", Toast.LENGTH_SHORT).show()
                            },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear", color = colors.textPrimary)
                        }
                    }
                    Button(
                        onClick = {
                            val trimmedClient = clientIdInput.trim()
                            if (GoogleAccountTokenVault.isValidOAuthClientId(trimmedClient) &&
                                onSaveCredentials(trimmedClient)
                            ) {
                                Toast.makeText(context, "Cloud OAuth Client ID verified & saved", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            } else {
                                validationError = "Enter a valid *.apps.googleusercontent.com Client ID."
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        ),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Verify & Save", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Optional Google Drive Sync Controls Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDark) Color(0xFF0B0B0E) else Color.White)
                        .border(1.dp, if (isDark) Color(0x22FFFFFF) else Color(0x16000000), RoundedCornerShape(12.dp))
                        .clickable {
                            val next = !includeDriveToggle
                            includeDriveToggle = next
                            onToggleDriveSync(next)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Sync Google Drive Photos",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Include Drive photos/videos via drive.readonly with zero manual picking",
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = includeDriveToggle,
                        onCheckedChange = { next ->
                            includeDriveToggle = next
                            onToggleDriveSync(next)
                        }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDark) Color(0xFF0B0B0E) else Color.White)
                        .border(1.dp, if (isDark) Color(0x22FFFFFF) else Color(0x16000000), RoundedCornerShape(12.dp))
                        .clickable {
                            val next = !autoBackupDriveToggle
                            autoBackupDriveToggle = next
                            onToggleDriveAutoBackup(next)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Sync Device Photos to My Drive",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Back up Camera & Screenshots into your private Glimpse Cloud Drive folder",
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = autoBackupDriveToggle,
                        onCheckedChange = { next ->
                            autoBackupDriveToggle = next
                            onToggleDriveAutoBackup(next)
                        }
                    )
                }
            }

            // Complete 7-Step Google Auth Platform Setup Guide
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Step-by-Step Google Cloud Setup Guide",
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                CloudSetupGuideCatalog.steps.forEach { step ->
                    SetupStepCard(
                        step = step,
                        onActionClick = step.actionUrl?.let { url ->
                            {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }.onFailure {
                                    Toast.makeText(context, "Unable to open browser", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CopyInfoRow(
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val rowBg = if (isDark) Color(0xFF0B0B0E) else Color.White
    val rowBorder = if (isDark) Color(0x22FFFFFF) else Color(0x16000000)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .border(1.dp, rowBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onCopy)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Text(
                text = value,
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy", tint = colors.textPrimary, modifier = Modifier.size(15.dp))
            Text("Copy", color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SetupStepCard(
    step: CloudSetupStepSpec,
    onActionClick: (() -> Unit)? = null
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isDark) Color(0xFF0E0E12) else Color.White)
            .border(1.dp, if (isDark) Color(0x1EFFFFFF) else Color(0x12000000), RoundedCornerShape(12.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(colors.primaryButtonFill),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${step.stepNumber}",
                color = colors.primaryButtonContent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = step.title, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = step.consolePath,
                color = if (isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium
            )
            Text(text = step.body, color = colors.textSecondary, fontSize = 11.sp, lineHeight = 16.sp)
            if (!step.actionLabel.isNullOrBlank() && onActionClick != null) {
                Row(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color(0x223B82F6) else Color(0xFFEFF6FF))
                        .border(1.dp, if (isDark) Color(0x4460A5FA) else Color(0xFFBFDBFE), CircleShape)
                        .clickable(onClick = onActionClick)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = step.actionLabel,
                        tint = if (isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = step.actionLabel,
                        color = if (isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
