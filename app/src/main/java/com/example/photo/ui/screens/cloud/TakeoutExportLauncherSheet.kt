package com.example.photo.ui.screens.cloud

import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.cloud.B2VaultManager
import com.example.photo.engine.cloud.DetectedTakeoutZip
import com.example.photo.engine.cloud.TakeoutArchiveImportSummary
import com.example.photo.engine.cloud.TakeoutArchiveImporter
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.StatusSuccess

/**
 * 1-Tap Google Takeout Private Vault Sheet:
 * - Launches official `https://takeout.google.com/settings/takeout/custom/photos` via Chrome Custom Tab.
 * - Shows concise 3-step export walkthrough (`Deselect All -> Google Photos only -> Download ZIP`).
 * - Auto-detects downloaded `takeout-*.zip` (single or multi-part) with 1-tap isolated extraction +
 *   safe ZIP cleanup option after verifying import.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TakeoutExportLauncherSheet(
    detectedZips: List<DetectedTakeoutZip>,
    isImporting: Boolean,
    importProgressText: String?,
    lastSummary: TakeoutArchiveImportSummary?,
    onScanDownloads: () -> Unit,
    onImportDetectedZips: (List<Uri>) -> Unit,
    onPickZipManual: () -> Unit,
    onDeleteSourceZips: (List<Uri>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetContainer = if (colors.isDark) Color(0xFF0A0B0E) else Color(0xFFF6F7FA)
    val cardFill = if (colors.isDark) Color(0xFF14161B) else Color.White

    ModalBottomSheet(
        onDismissRequest = { if (!isImporting) onDismiss() },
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
                        text = "Google Takeout Private Vault",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Zero Gallery Leak • Extracted into Glimpse's private .nomedia vault",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
                IconButton(onClick = onDismiss, enabled = !isImporting) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.textSecondary)
                }
            }

            // Card 1: Request Full Export + 3-step guide
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardFill,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Archive,
                            contentDescription = null,
                            tint = Color(0xFF3B82F6),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "3-Step Full Library Export",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = "1. Tap Request Full Export below to open Google Takeout.\n" +
                            "2. Keep only Google Photos checked, select .zip format, and create export.\n" +
                            "3. Download all takeout-*.zip parts, then return here to import.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = colors.textSecondary
                    )
                    Button(
                        onClick = {
                            runCatching {
                                CustomTabsIntent.Builder()
                                    .setShowTitle(true)
                                    .build()
                                    .launchUrl(context, Uri.parse(TakeoutArchiveImporter.TAKEOUT_EXPORT_URL))
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF2563EB),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Request Full Export", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Card 2: Auto-detected Takeout ZIPs in Downloads
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardFill,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.FolderZip,
                                contentDescription = null,
                                tint = Color(0xFF22C55E),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Detected ZIPs in Downloads (${detectedZips.size})",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                        IconButton(onClick = onScanDownloads, enabled = !isImporting, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rescan Downloads", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }

                    if (detectedZips.isEmpty()) {
                        Text(
                            text = "No takeout-*.zip archives found yet in Downloads. Tap ZIP Downloaded after downloading or pick manually.",
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    } else {
                        detectedZips.forEach { zip ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.cardFill.copy(alpha = 0.6f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = zip.displayName,
                                    fontSize = 12.5.sp,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = B2VaultManager.formatCompactBytes(zip.sizeBytes),
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    if (isImporting) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = Color(0xFF22C55E),
                                trackColor = colors.borderSubtle
                            )
                            Text(
                                text = importProgressText ?: "Extracting into isolated private vault...",
                                fontSize = 12.sp,
                                color = Color(0xFF34D399)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickZipManual,
                            enabled = !isImporting,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Select ZIP(s)", fontSize = 12.5.sp, maxLines = 1)
                        }

                        Button(
                            onClick = {
                                if (detectedZips.isNotEmpty()) {
                                    onImportDetectedZips(detectedZips.map { it.uri })
                                } else {
                                    onScanDownloads()
                                }
                            },
                            enabled = !isImporting,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StatusSuccess,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (detectedZips.isNotEmpty()) "Import Private Vault" else "ZIP Downloaded",
                                fontSize = 12.5.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (lastSummary != null && lastSummary.importedCount > 0) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StatusSuccess.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Imported ${lastSummary.importedCount} items safely (${B2VaultManager.formatCompactBytes(lastSummary.totalExtractedBytes)})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Stored privately in Glimpse Vault (.nomedia). Hidden from device Gallery.",
                                fontSize = 11.5.sp,
                                color = colors.textSecondary
                            )
                        }
                        if (detectedZips.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onDeleteSourceZips(detectedZips.map { it.uri }) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Verify & Delete Source ZIP(s) to Reclaim Space", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
