package com.example.photo.ui.screens.cloud

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.photo.engine.cloud.B2VaultAccount
import com.example.photo.engine.cloud.B2VaultManager
import com.example.photo.engine.cloud.CloudAccountOption
import com.example.photo.engine.cloud.CloudImageLoader
import com.example.photo.engine.db.dao.CloudProvider
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.StatusWarning

/**
 * Instagram-style Frosted Liquid Glass Multi-Account & Multi-Bucket Switcher Sheet
 * triggered by Long-Press on the bottom-right `Photos` circle icon or Cloud Hub header pill.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudAccountSwitcherSheet(
    accounts: List<CloudAccountOption>,
    b2Buckets: List<B2VaultAccount>,
    onSelectAccount: (CloudAccountOption) -> Unit,
    onAddGoogleAccount: () -> Unit,
    onAddBackblazeB2: () -> Unit,
    onRemoveB2Bucket: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetContainer = if (colors.isDark) Color(0xFF0A0B0E) else Color(0xFFF6F7FA)
    val cardFill = if (colors.isDark) Color(0xFF14161B) else Color.White

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetContainer,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.textMuted.copy(alpha = 0.45f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Switch Cloud Space",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Double-tap the Photos button anytime to cycle accounts",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.textSecondary)
                }
            }

            if (accounts.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardFill,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No cloud accounts linked yet",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Connect Gmail / Google Photos or link free 10 GB Backblaze B2 private buckets below.",
                            fontSize = 12.5.sp,
                            color = colors.textSecondary
                        )
                    }
                }
            } else {
                accounts.forEach { option ->
                    val b2Info = if (option.provider == CloudProvider.BACKBLAZE_B2) {
                        b2Buckets.firstOrNull { it.bucketId == option.id }
                    } else null
                    val accentRing = when {
                        option.isActive && option.provider == CloudProvider.BACKBLAZE_B2 -> Color(0xFF38BDF8)
                        option.isActive -> Color(0xFF3B82F6)
                        else -> colors.borderSubtle
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cardFill,
                        border = BorderStroke(if (option.isActive) 1.5.dp else 1.dp, accentRing),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                onSelectAccount(option)
                                onDismiss()
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (option.provider == CloudProvider.BACKBLAZE_B2) {
                                                Color(0xFF0EA5E9).copy(alpha = 0.16f)
                                            } else {
                                                Color(0xFF3B82F6).copy(alpha = 0.14f)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!option.avatarUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = option.avatarUrl,
                                            imageLoader = CloudImageLoader.get(androidx.compose.ui.platform.LocalContext.current),
                                            contentDescription = option.primaryTitle,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (option.provider == CloudProvider.BACKBLAZE_B2) {
                                                if (b2Info?.encryptionEnabled == true) Icons.Rounded.EnhancedEncryption else Icons.Rounded.CloudDone
                                            } else {
                                                Icons.Rounded.Person
                                            },
                                            contentDescription = null,
                                            tint = if (option.provider == CloudProvider.BACKBLAZE_B2) {
                                                Color(0xFF38BDF8)
                                            } else {
                                                Color(0xFF3B82F6)
                                            },
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = option.primaryTitle,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = if (option.provider == CloudProvider.BACKBLAZE_B2) {
                                                Color(0xFF0EA5E9).copy(alpha = 0.16f)
                                            } else {
                                                Color(0xFF3B82F6).copy(alpha = 0.14f)
                                            }
                                        ) {
                                            Text(
                                                text = option.badgeLabel,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (option.provider == CloudProvider.BACKBLAZE_B2) {
                                                    Color(0xFF38BDF8)
                                                } else {
                                                    Color(0xFF60A5FA)
                                                },
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = option.secondarySubtitle,
                                        fontSize = 12.sp,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (b2Info != null && !option.isActive) {
                                    IconButton(
                                        onClick = { onRemoveB2Bucket(b2Info.bucketId) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove bucket",
                                            tint = colors.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                if (option.isActive) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Active",
                                        tint = if (option.provider == CloudProvider.BACKBLAZE_B2) {
                                            Color(0xFF38BDF8)
                                        } else {
                                            Color(0xFF3B82F6)
                                        },
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            if (b2Info != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LinearProgressIndicator(
                                        progress = { b2Info.usedFraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(CircleShape),
                                        color = if (b2Info.isNearQuotaWarning) StatusWarning else Color(0xFF38BDF8),
                                        trackColor = colors.borderSubtle
                                    )
                                    if (b2Info.isNearQuotaWarning) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.WarningAmber,
                                                contentDescription = null,
                                                tint = StatusWarning,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Approaching 10 GB free limit (${B2VaultManager.formatCompactBytes(b2Info.storageUsedBytes)})",
                                                fontSize = 11.sp,
                                                color = StatusWarning
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onAddGoogleAccount()
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Gmail", fontSize = 13.sp, maxLines = 1)
                }

                Button(
                    onClick = {
                        onDismiss()
                        onAddBackblazeB2()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0EA5E9),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Backblaze B2", fontSize = 13.sp, maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

/**
 * Frosted Liquid Glass Setup Sheet for adding a private 10 GB Backblaze B2 bucket via S3 credentials.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectBackblazeB2Sheet(
    isConnecting: Boolean,
    errorMessage: String?,
    onConnect: (
        label: String,
        keyId: String,
        applicationKey: String,
        bucketName: String,
        s3Endpoint: String,
        encryptionEnabled: Boolean,
        passphrase: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetContainer = if (colors.isDark) Color(0xFF0A0B0E) else Color(0xFFF6F7FA)

    var label by rememberSaveable { mutableStateOf("") }
    var keyId by rememberSaveable { mutableStateOf("") }
    var applicationKey by rememberSaveable { mutableStateOf("") }
    var bucketName by rememberSaveable { mutableStateOf("") }
    var s3Endpoint by rememberSaveable { mutableStateOf("") }
    var showSecret by rememberSaveable { mutableStateOf(false) }
    var encryptionEnabled by rememberSaveable { mutableStateOf(false) }
    var passphrase by rememberSaveable { mutableStateOf("") }
    var showGuideSheet by rememberSaveable { mutableStateOf(false) }
    var guideInitialStep by rememberSaveable { mutableIntStateOf(1) }

    ModalBottomSheet(
        onDismissRequest = { if (!isConnecting) onDismiss() },
        sheetState = sheetState,
        containerColor = sheetContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Connect Backblaze B2 Vault",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Link any free 10 GB private bucket via S3-Compatible API keys",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
                IconButton(onClick = onDismiss, enabled = !isConnecting) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.textSecondary)
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0EA5E9).copy(alpha = if (colors.isDark) 0.14f else 0.10f),
                border = BorderStroke(1.dp, Color(0xFF0EA5E9).copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        guideInitialStep = 1
                        showGuideSheet = true
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MenuBook,
                        contentDescription = null,
                        tint = Color(0xFF0EA5E9),
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "How to get these keys? (Step-by-Step Guide)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Step-by-Step Setup Guide • 2 min • Avoid 403 errors",
                            fontSize = 11.5.sp,
                            color = colors.textSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.HelpOutline,
                        contentDescription = "Open Setup Guide",
                        tint = Color(0xFF0EA5E9),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Vault Label (e.g., My B2 Vault 1)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = keyId,
                onValueChange = { keyId = it },
                label = { Text("Application Key ID (keyID)") },
                trailingIcon = {
                    IconButton(onClick = {
                        guideInitialStep = 5
                        showGuideSheet = true
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.HelpOutline,
                            contentDescription = "Where to find keyID",
                            tint = Color(0xFF0EA5E9)
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = applicationKey,
                onValueChange = { applicationKey = it },
                label = { Text("Application Key (Secret)") },
                singleLine = true,
                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showSecret = !showSecret }) {
                            Icon(
                                if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle visibility"
                            )
                        }
                        IconButton(onClick = {
                            guideInitialStep = 5
                            showGuideSheet = true
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.HelpOutline,
                                contentDescription = "Where to find Application Key",
                                tint = Color(0xFF0EA5E9)
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = bucketName,
                onValueChange = { bucketName = it },
                label = { Text("Bucket Name (case-sensitive)") },
                supportingText = {
                    Text(
                        text = "Must match exact Backblaze B2 bucket casing (e.g., glimpse vs Glimpse)",
                        fontSize = 11.sp,
                        color = colors.textSecondary
                    )
                },
                trailingIcon = {
                    IconButton(onClick = {
                        guideInitialStep = 2
                        showGuideSheet = true
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.HelpOutline,
                            contentDescription = "Bucket name rules",
                            tint = Color(0xFF0EA5E9)
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = s3Endpoint,
                onValueChange = { s3Endpoint = it },
                label = { Text("S3 Endpoint (e.g., s3.us-west-004.backblazeb2.com)") },
                trailingIcon = {
                    IconButton(onClick = {
                        guideInitialStep = 3
                        showGuideSheet = true
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.HelpOutline,
                            contentDescription = "Where to copy S3 Endpoint",
                            tint = Color(0xFF0EA5E9)
                        )
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (colors.isDark) Color(0xFF14161B) else Color.White,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Client-Side Vault Encryption",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Encrypt media locally with XChaCha20-Poly1305 before uploading",
                                fontSize = 11.5.sp,
                                color = colors.textSecondary
                            )
                        }
                        Switch(
                            checked = encryptionEnabled,
                            onCheckedChange = { encryptionEnabled = it }
                        )
                    }
                    AnimatedVisibility(visible = encryptionEnabled) {
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = { Text("Encryption Passphrase") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFEF4444).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = errorMessage,
                            fontSize = 12.5.sp,
                            color = Color(0xFFF87171)
                        )
                        TextButton(
                            onClick = {
                                guideInitialStep = B2SetupGuideCatalog.resolveHighlightStep(errorMessage)
                                showGuideSheet = true
                            }
                        ) {
                            Text(
                                text = "View Troubleshooting Steps",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF38BDF8)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onConnect(
                        label.trim(),
                        keyId.trim(),
                        applicationKey.trim(),
                        bucketName.trim(),
                        s3Endpoint.trim(),
                        encryptionEnabled,
                        passphrase.trim()
                    )
                },
                enabled = !isConnecting && keyId.isNotBlank() && applicationKey.isNotBlank() && bucketName.isNotBlank() && s3Endpoint.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0EA5E9),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isConnecting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Verifying S3 Bucket...")
                } else {
                    Text("Test & Connect Bucket", fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showGuideSheet) {
        B2SetupGuideSheet(
            initialHighlightStep = guideInitialStep,
            diagnosticMessage = errorMessage,
            onBackToForm = { showGuideSheet = false },
            onDismiss = { showGuideSheet = false }
        )
    }
}
