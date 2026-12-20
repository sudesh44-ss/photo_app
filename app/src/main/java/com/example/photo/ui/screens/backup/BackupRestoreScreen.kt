package com.example.photo.ui.screens.backup

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.GlimpseBackupManager
import com.example.photo.engine.backup.ArchiveContainerCodec
import com.example.photo.engine.backup.BackupCategoryStats
import com.example.photo.engine.backup.BackupRetentionPolicy
import com.example.photo.engine.backup.BackupRetentionStatus
import com.example.photo.engine.backup.BackupShareHelper
import com.example.photo.engine.backup.GlimpseBackupPreview
import com.example.photo.engine.backup.GlimpseBackupSelection
import com.example.photo.engine.backup.GlimpsePortableBackupExportResult
import com.example.photo.engine.backup.GlimpsePortableRestoreResult
import com.example.photo.ui.components.GlassIconRing
import com.example.photo.ui.components.GlassPrimaryButton
import com.example.photo.ui.components.GlassSecondaryButton
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.GlimpseAlertDialog
import com.example.photo.ui.components.GlimpseGlassTokens
import com.example.photo.ui.components.GlimpseSecondaryDialogButton
import com.example.photo.ui.components.glimpseGlassTextFieldColors
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Granular Encrypted App Backup & Zero-Reprocess Instant-Restore Screen (`Settings -> Backup & Restore`):
 * - Exports & selectively restores all App Settings, People & Face Clusters, AI/OCR/Places/Duplicate Stats,
 *   and Cloud/Takeout Vault links into signed `.glimpsebackup` archives (`XChaCha20-Poly1305` optional).
 */
@Composable
fun BackupRestoreScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val activeB2Bucket by viewModel.activeB2Bucket.collectAsState()
    val backupRetentionLimit by viewModel.backupRetentionLimit.collectAsState()

    var stats by remember { mutableStateOf(BackupCategoryStats()) }
    var retentionStatus by remember { mutableStateOf(BackupRetentionStatus()) }
    var isLoadingStats by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }
    var isInspecting by remember { mutableStateOf(false) }
    var isRestoring by remember { mutableStateOf(false) }

    // Granular backup selection
    var includeSettings by remember { mutableStateOf(true) }
    var includePeople by remember { mutableStateOf(true) }
    var includeAiAndPlaces by remember { mutableStateOf(true) }
    var includeCloudLinks by remember { mutableStateOf(true) }

    // Security & B2 options
    var protectWithPassword by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf("") }
    var exportPasswordConfirm by remember { mutableStateOf("") }
    var alsoUploadToB2 by remember { mutableStateOf(false) }

    // Restore inspection & selective restore state
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePasswordPromptUri by remember { mutableStateOf<Uri?>(null) }
    var restorePasswordInput by remember { mutableStateOf("") }
    var restorePasswordError by remember { mutableStateOf<String?>(null) }
    var restorePreview by remember { mutableStateOf<GlimpseBackupPreview?>(null) }
    var activeRestorePassword by remember { mutableStateOf<String?>(null) }

    var restoreSettingsChecked by remember { mutableStateOf(true) }
    var restorePeopleChecked by remember { mutableStateOf(true) }
    var restoreAiChecked by remember { mutableStateOf(true) }
    var restoreCloudChecked by remember { mutableStateOf(true) }

    var lastStatusBanner by remember { mutableStateOf<String?>(null) }
    var readyExportResult by remember { mutableStateOf<GlimpsePortableBackupExportResult?>(null) }

    LaunchedEffect(Unit) {
        isLoadingStats = true
        stats = viewModel.loadPortableBackupStats(context)
        retentionStatus = viewModel.loadBackupRetentionStatus(context)
        isLoadingStats = false
    }

    val currentSelection = remember(includeSettings, includePeople, includeAiAndPlaces, includeCloudLinks) {
        GlimpseBackupSelection(
            includeSettings = includeSettings,
            includePeopleAndFaces = includePeople,
            includeAiAndPlacesIndex = includeAiAndPlaces,
            includeCloudAndTakeoutLinks = includeCloudLinks
        )
    }
    val estimatedTotalBytes = remember(stats, currentSelection) {
        stats.totalEstimatedBytes(currentSelection)
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        if (destUri == null) return@rememberLauncherForActivityResult
        isExporting = true
        val pwd = if (protectWithPassword) exportPassword else null
        viewModel.exportPortableBackupArchive(
            context = context,
            destinationUri = destUri,
            selection = currentSelection,
            password = pwd,
            alsoUploadToB2 = alsoUploadToB2 && activeB2Bucket != null
        ) { res ->
            isExporting = false
            if (res.success) {
                retentionStatus = BackupRetentionStatus(
                    retainedCount = res.localRetainedCount,
                    retainedTotalBytes = res.localRetainedTotalBytes,
                    lastCleanedCount = res.localCleanedCount,
                    b2RetainedCount = retentionStatus.b2RetainedCount,
                    b2CleanedCount = res.b2PrunedCount
                )
                val sizeLabel = GlimpseBackupManager.formatByteSize(res.archiveSizeBytes)
                val encLabel = if (res.encrypted) " (XChaCha20-Poly1305 encrypted)" else ""
                val cleanNote = if (res.localCleanedCount > 0) " • Auto-cleaned ${res.localCleanedCount} older local backup(s)" else ""
                val b2Note = res.b2UploadMessage?.let { " • $it" }.orEmpty()
                val msg = "Exported .glimpsebackup • $sizeLabel$encLabel$cleanNote$b2Note"
                readyExportResult = res
                lastStatusBanner = msg
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            } else {
                val err = res.errorMessage ?: "Export failed"
                lastStatusBanner = err
                Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            }
        }
    }

    val inspectPickedBackup: (Uri, String?) -> Unit = { uri, pwd ->
        isInspecting = true
        viewModel.inspectPortableBackupArchive(context, uri, pwd) { preview ->
            isInspecting = false
            when {
                preview.corrupted -> {
                    restorePasswordPromptUri = null
                    restorePreview = null
                    Toast.makeText(context, preview.errorMessage ?: "Invalid backup archive", Toast.LENGTH_LONG).show()
                }
                preview.requiresPassword -> {
                    restorePreview = null
                    restorePasswordPromptUri = uri
                    restorePasswordError = if (preview.wrongPassword) "Incorrect password — try again." else null
                }
                else -> {
                    restorePasswordPromptUri = null
                    restorePasswordError = null
                    pendingRestoreUri = uri
                    activeRestorePassword = pwd
                    restorePreview = preview
                    restoreSettingsChecked = preview.hasSettings
                    restorePeopleChecked = preview.hasPeopleAndFaces
                    restoreAiChecked = preview.hasAiAndPlacesIndex
                    restoreCloudChecked = preview.hasCloudAndTakeoutLinks
                }
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        if (pickedUri != null) {
            restorePasswordInput = ""
            restorePasswordError = null
            inspectPickedBackup(pickedUri, null)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(
            title = "Backup & Restore",
            onBackClick = onBackClick
        )

        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = AppSpacing.sm,
                bottom = AppSpacing.bottomScrollPadding
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            // 1. Live Archive Status & Zero-Reprocess Summary Card
            item {
                val shape = RoundedCornerShape(AppRadii.cardLarge)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(colors.cardFillBrush)
                        .border(1.dp, colors.cardBorderBrush, shape)
                        .padding(AppSpacing.xl)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassIconRing(
                            icon = AppIcons.BackupRestore,
                            size = 54.dp,
                            iconSize = 26.dp
                        )
                        Text(
                            text = "Encrypted App Backup (.glimpsebackup)",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        )
                        Text(
                            text = if (isLoadingStats) {
                                "Calculating settings, faces & AI index size..."
                            } else {
                                "Estimated Archive Size: ${GlimpseBackupManager.formatByteSize(estimatedTotalBytes)}"
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = Color(0xFF38BDF8),
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "Zero-Reprocess Restore re-links faces, OCR text, Places & Favorites straight to live MediaStore photos without re-scanning.",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = colors.textSecondary,
                                lineHeight = 16.sp
                            )
                        )

                        if (isExporting || isInspecting || isRestoring) {
                            Spacer(modifier = Modifier.height(6.dp))
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = colors.textPrimary
                            )
                            Text(
                                text = when {
                                    isExporting -> "Packing & signing .glimpsebackup archive..."
                                    isInspecting -> "Inspecting .glimpsebackup archive..."
                                    else -> "Restoring settings & re-linking AI indexes..."
                                },
                                style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                            )
                        }

                        lastStatusBanner?.let { banner ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0x1E22C55E))
                                    .border(1.dp, Color(0x5522C55E), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF22C55E),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = banner,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = colors.textPrimary,
                                        lineHeight = 16.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 1.5 Inline "Backup File Ready & Save to Cloud" Completion Card (`1-Tap Share to Telegram / Drive`)
            item {
                AnimatedVisibility(
                    visible = readyExportResult != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    readyExportResult?.let { ready ->
                        val cardShape = RoundedCornerShape(AppRadii.cardLarge)
                        val readySize = GlimpseBackupManager.formatByteSize(ready.archiveSizeBytes)
                        val filePill = "${ready.fileName.ifBlank { "Glimpse_Backup.glimpsebackup" }} • $readySize"
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(colors.cardFillBrush)
                                .border(1.5.dp, Color(0xFF22C55E).copy(alpha = 0.55f), cardShape)
                                .padding(AppSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x2422C55E))
                                            .border(1.dp, Color(0x6622C55E), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF22C55E),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "Backup File Ready",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                color = colors.textPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        Text(
                                            text = ready.displayLocation.ifBlank { "Saved cleanly via Storage Access" },
                                            style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { readyExportResult = null },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (colors.isDark) Color(0x1E38BDF8) else Color(0x140284C7))
                                    .border(1.dp, Color(0x4438BDF8), CircleShape)
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = filePill,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color(0xFF38BDF8),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }

                            Text(
                                text = "Your backup file is ready. Save a copy to Telegram (Saved Messages), Google Drive, or another cloud storage so you can easily find and restore your settings and AI stats anytime in the future.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    lineHeight = 18.sp
                                )
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        val shareTarget = ready.shareUri
                                        if (shareTarget == null || !BackupShareHelper.launchShareToCloudChooser(context, shareTarget, ready.fileName)) {
                                            Toast.makeText(context, "Unable to open share sheet for this backup file.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primaryButtonFill,
                                        contentColor = colors.primaryButtonContent
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Save to Cloud / Share",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                GlimpseSecondaryDialogButton(
                                    text = "Dismiss",
                                    onClick = { readyExportResult = null }
                                )
                            }
                        }
                    }
                }
            }

            // 2. Granular Interactive Category Checklist
            item {
                val shape = RoundedCornerShape(AppRadii.cardLarge)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(colors.cardFillBrush)
                        .border(1.dp, colors.cardBorderBrush, shape)
                        .padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Select What to Back Up",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    )
                    Text(
                        text = "Uncheck any category you want to omit from the exported archive.",
                        style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    BackupCategoryToggleRow(
                        icon = Icons.Outlined.Settings,
                        title = "All App Settings & Preferences",
                        subtitle = "${stats.settingsKeysCount} keys (Theme, Notification Badge, Ambient Light, YouTube Video, EXIF strip, ETA benchmarks)",
                        sizeLabel = "~${GlimpseBackupManager.formatByteSize(stats.settingsEstimatedBytes)}",
                        checked = includeSettings,
                        onCheckedChange = { includeSettings = it }
                    )
                    HorizontalDivider(color = colors.border)

                    BackupCategoryToggleRow(
                        icon = Icons.Outlined.Face,
                        title = "People & Face Clustering Data",
                        subtitle = "${stats.peopleCount} people clusters · ${stats.faceLinksCount} crops, embeddings & assigned names",
                        sizeLabel = "~${GlimpseBackupManager.formatByteSize(stats.peopleEstimatedBytes)}",
                        checked = includePeople,
                        onCheckedChange = { includePeople = it }
                    )
                    HorizontalDivider(color = colors.border)

                    BackupCategoryToggleRow(
                        icon = Icons.Outlined.Psychology,
                        title = "AI Arrangement Stats, OCR & Places Index",
                        subtitle = "${stats.analyzedMediaCount} analyzed · ${stats.ocrCount} OCR · ${stats.placesCount} Places · ${stats.duplicatesCount} duplicate links",
                        sizeLabel = "~${GlimpseBackupManager.formatByteSize(stats.aiEstimatedBytes)}",
                        checked = includeAiAndPlaces,
                        onCheckedChange = { includeAiAndPlaces = it }
                    )
                    HorizontalDivider(color = colors.border)

                    BackupCategoryToggleRow(
                        icon = Icons.Outlined.CloudUpload,
                        title = "Cloud & Takeout Vault Links",
                        subtitle = "${stats.cloudLinksCount} Google Photos, Backblaze B2 & Takeout index entries",
                        sizeLabel = "~${GlimpseBackupManager.formatByteSize(stats.cloudEstimatedBytes)}",
                        checked = includeCloudLinks,
                        onCheckedChange = { includeCloudLinks = it }
                    )
                }
            }

            // 3. Passphrase Protection & B2 Vault Mirror Card
            item {
                val shape = RoundedCornerShape(AppRadii.cardLarge)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(colors.cardFillBrush)
                        .border(1.dp, colors.cardBorderBrush, shape)
                        .padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { protectWithPassword = !protectWithPassword },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = if (protectWithPassword) Color(0xFF38BDF8) else colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Protect with Password",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Text(
                                    text = "Encrypts archive using XChaCha20-Poly1305 AEAD",
                                    style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                                )
                            }
                        }
                        Switch(
                            checked = protectWithPassword,
                            onCheckedChange = { protectWithPassword = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF38BDF8)
                            )
                        )
                    }

                    AnimatedVisibility(visible = protectWithPassword) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = exportPassword,
                                onValueChange = { exportPassword = it },
                                label = { Text("Backup Passphrase (min 4 chars)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                colors = glimpseGlassTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = exportPasswordConfirm,
                                onValueChange = { exportPasswordConfirm = it },
                                label = { Text("Confirm Passphrase") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                isError = exportPasswordConfirm.isNotEmpty() && exportPassword != exportPasswordConfirm,
                                colors = glimpseGlassTextFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    HorizontalDivider(color = colors.border)

                    val hasB2 = activeB2Bucket != null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = hasB2) { alsoUploadToB2 = !alsoUploadToB2 },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudUpload,
                                contentDescription = null,
                                tint = if (alsoUploadToB2 && hasB2) Color(0xFF34D399) else colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Also upload copy to active Backblaze B2 Vault",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = if (hasB2) colors.textPrimary else colors.textSecondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Text(
                                    text = activeB2Bucket?.let { "Target bucket: ${it.label}" }
                                        ?: "Connect a Backblaze B2 vault in Photos tab to mirror remotely",
                                    style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                                )
                            }
                        }
                        Switch(
                            checked = alsoUploadToB2 && hasB2,
                            enabled = hasB2,
                            onCheckedChange = { alsoUploadToB2 = it }
                        )
                    }

                    HorizontalDivider(color = colors.border)

                    // Smart Auto-Retention Selector (`2`, `3 (Recommended)`, `5`, `All`)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Auto-keep recent backups",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "Automatically delete older .glimpsebackup files after creating a new backup",
                            style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BackupRetentionPolicy.RETENTION_OPTIONS.forEach { limitOption ->
                                val selected = backupRetentionLimit == limitOption
                                val chipFill = if (selected) colors.primaryButtonFill else colors.cardFill
                                val chipText = if (selected) colors.primaryButtonContent else colors.textPrimary
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(chipFill)
                                        .border(
                                            1.dp,
                                            if (selected) colors.primaryButtonFill else colors.border,
                                            CircleShape
                                        )
                                        .clickable { viewModel.setBackupRetentionLimit(limitOption) }
                                        .padding(horizontal = 13.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = BackupRetentionPolicy.optionLabel(limitOption),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = chipText,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    )
                                }
                            }
                        }

                        val totalRetainedSizeLabel = GlimpseBackupManager.formatByteSize(retentionStatus.retainedTotalBytes)
                        val cleanedParts = buildList {
                            if (retentionStatus.lastCleanedCount > 0) add("${retentionStatus.lastCleanedCount} local auto-cleaned")
                            if (retentionStatus.b2CleanedCount > 0) add("${retentionStatus.b2CleanedCount} B2 auto-cleaned")
                        }
                        val statusLine = buildString {
                            append("Retained backups: ${retentionStatus.retainedCount} ($totalRetainedSizeLabel)")
                            if (cleanedParts.isNotEmpty()) {
                                append(" • Last run: ${cleanedParts.joinToString(", ")}")
                            }
                        }
                        Text(
                            text = statusLine,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color(0xFF38BDF8),
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
            }

            // 4. Primary Create & Pick-to-Restore Buttons
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassPrimaryButton(
                        text = if (isExporting) "Creating Backup..." else "Create Backup (.glimpsebackup)",
                        icon = AppIcons.BackupRestore,
                        enabled = !isExporting && !isInspecting && !isRestoring && currentSelection.hasAnySelected,
                        onClick = {
                            if (protectWithPassword) {
                                if (exportPassword.length < 4) {
                                    Toast.makeText(context, "Passphrase must be at least 4 characters.", Toast.LENGTH_SHORT).show()
                                    return@GlassPrimaryButton
                                }
                                if (exportPassword != exportPasswordConfirm) {
                                    Toast.makeText(context, "Passphrases do not match.", Toast.LENGTH_SHORT).show()
                                    return@GlassPrimaryButton
                                }
                            }
                            createBackupLauncher.launch(ArchiveContainerCodec.defaultBackupFilename())
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    GlassSecondaryButton(
                        text = if (isInspecting || isRestoring) "Preparing Restore..." else "Restore from Backup",
                        icon = Icons.Outlined.FolderOpen,
                        enabled = !isExporting && !isInspecting && !isRestoring,
                        onClick = {
                            openBackupLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 5. Selective Restore Preview Card (appears after inspecting any `.glimpsebackup` file)
            restorePreview?.takeIf { it.canInspectSummary }?.let { preview ->
                item {
                    val shape = RoundedCornerShape(AppRadii.cardLarge)
                    val dateStr = remember(preview.createdAtMs) {
                        if (preview.createdAtMs > 0L) {
                            SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(preview.createdAtMs))
                        } else "Unknown date"
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(colors.cardFillBrush)
                            .border(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), shape)
                            .padding(AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Description, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                            Column {
                                Text(
                                    text = "Archive Ready for Zero-Reprocess Restore",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = "$dateStr • ${GlimpseBackupManager.formatByteSize(preview.archiveBytesSize)}${if (preview.isEncryptedArchive) " • Encrypted" else ""}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                                )
                            }
                        }

                        HorizontalDivider(color = colors.border)

                        if (preview.hasSettings) {
                            RestoreSelectCheckboxRow(
                                label = "App Settings & Preferences (${preview.settingsCount} keys)",
                                checked = restoreSettingsChecked,
                                onToggle = { restoreSettingsChecked = it }
                            )
                        }
                        if (preview.hasPeopleAndFaces) {
                            RestoreSelectCheckboxRow(
                                label = "People & Face Clusters (${preview.peopleCount} people · ${preview.faceLinksCount} faces)",
                                checked = restorePeopleChecked,
                                onToggle = { restorePeopleChecked = it }
                            )
                        }
                        if (preview.hasAiAndPlacesIndex) {
                            RestoreSelectCheckboxRow(
                                label = "AI Stats, OCR & Places (${preview.aiMediaCount} items · ${preview.ocrCount} OCR · ${preview.placesCount} Places)",
                                checked = restoreAiChecked,
                                onToggle = { restoreAiChecked = it }
                            )
                        }
                        if (preview.hasCloudAndTakeoutLinks) {
                            RestoreSelectCheckboxRow(
                                label = "Cloud & Takeout Links (${preview.cloudLinksCount} entries)",
                                checked = restoreCloudChecked,
                                onToggle = { restoreCloudChecked = it }
                            )
                        }

                        val restoreSel = GlimpseBackupSelection(
                            includeSettings = restoreSettingsChecked && preview.hasSettings,
                            includePeopleAndFaces = restorePeopleChecked && preview.hasPeopleAndFaces,
                            includeAiAndPlacesIndex = restoreAiChecked && preview.hasAiAndPlacesIndex,
                            includeCloudAndTakeoutLinks = restoreCloudChecked && preview.hasCloudAndTakeoutLinks
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlimpseSecondaryDialogButton(
                                text = "Cancel",
                                onClick = {
                                    restorePreview = null
                                    pendingRestoreUri = null
                                    activeRestorePassword = null
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val srcUri = pendingRestoreUri ?: return@Button
                                    isRestoring = true
                                    viewModel.restorePortableBackupArchive(
                                        context = context,
                                        sourceUri = srcUri,
                                        selection = restoreSel,
                                        password = activeRestorePassword
                                    ) { result: GlimpsePortableRestoreResult ->
                                        isRestoring = false
                                        if (result.success) {
                                            restorePreview = null
                                            pendingRestoreUri = null
                                            activeRestorePassword = null
                                            val summaryMsg = "Restored ${result.restoredSettingsCount} settings, " +
                                                "${result.restoredPeopleCount} people, ${result.relinkedMediaCount} media items " +
                                                "(${result.ocrRestoredCount} OCR, ${result.placesRestoredCount} Places) — Zero scan needed!"
                                            lastStatusBanner = summaryMsg
                                            Toast.makeText(context, "Backup restored instantly!", Toast.LENGTH_LONG).show()
                                        } else {
                                            Toast.makeText(context, result.errorMessage ?: "Restore failed", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                enabled = !isRestoring && restoreSel.hasAnySelected,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonFill,
                                    contentColor = colors.primaryButtonContent
                                ),
                                modifier = Modifier.weight(1.4f)
                            ) {
                                Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restore Selected", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }

    // Encrypted Archive Passphrase Dialog (`GlimpseAlertDialog`)
    val lockedUri = restorePasswordPromptUri
    if (lockedUri != null) {
        GlimpseAlertDialog(
            onDismissRequest = { restorePasswordPromptUri = null },
            title = {
                Text(
                    text = "Unlock Encrypted Backup",
                    color = if (colors.isDark) Color.White else Color(0xFF0A0A0A),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter the passphrase used when creating this .glimpsebackup archive.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = if (colors.isDark) Color(0xFFB4B4C2) else Color(0xFF4B5563)
                        )
                    )
                    OutlinedTextField(
                        value = restorePasswordInput,
                        onValueChange = {
                            restorePasswordInput = it
                            restorePasswordError = null
                        },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = restorePasswordError != null,
                        colors = glimpseGlassTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    restorePasswordError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFFF6B6B))
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        inspectPickedBackup(lockedUri, restorePasswordInput)
                    },
                    enabled = restorePasswordInput.isNotEmpty() && !isInspecting,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (colors.isDark) Color.White else Color(0xFF111114),
                        contentColor = if (colors.isDark) Color.Black else Color.White
                    )
                ) {
                    Text("Unlock", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                GlimpseSecondaryDialogButton(
                    text = "Cancel",
                    onClick = { restorePasswordPromptUri = null }
                )
            }
        )
    }
}

@Composable
private fun BackupCategoryToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    sizeLabel: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (checked) Color(0x2238BDF8) else GlimpseGlassTokens.dialogContainerColor(colors.isDark))
                .border(
                    1.dp,
                    if (checked) Color(0x6638BDF8) else colors.border,
                    RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) Color(0xFF38BDF8) else colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (checked) colors.textPrimary else colors.textSecondary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = sizeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (checked) Color(0xFF38BDF8) else colors.textSecondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = colors.textSecondary,
                    lineHeight = 15.sp
                )
            )
        }

        RestoreCheckCircle(checked = checked)
    }
}

@Composable
private fun RestoreSelectCheckboxRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onToggle(!checked) }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                color = if (checked) colors.textPrimary else colors.textSecondary,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal
            ),
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        RestoreCheckCircle(checked = checked)
    }
}

@Composable
private fun RestoreCheckCircle(checked: Boolean) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .border(1.5.dp, if (checked) colors.textPrimary else colors.border, CircleShape)
            .background(if (checked) colors.textPrimary else Color.Transparent),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = colors.background,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}
