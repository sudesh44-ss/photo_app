package com.example.photo.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.diagnostics.CrashReportEntry
import com.example.photo.engine.diagnostics.CrashReportManager
import com.example.photo.engine.diagnostics.CrashReportType
import com.example.photo.ui.components.GlassIconRing
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BugReportDetailTab(val label: String) {
    NORMAL_ENGLISH("Normal English"),
    LOG_FORM("Log Form")
}

/**
 * `Settings -> Bug Report -> Crash & Issue Logs` screen.
 * 100% on-device crash & non-fatal issue viewer styled in Glimpse Frosted Liquid Glass.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BugReportScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val reportsVersion by CrashReportManager.reportsVersionFlow.collectAsState()

    var reports by remember { mutableStateOf<List<CrashReportEntry>>(emptyList()) }
    var selectedReport by remember { mutableStateOf<CrashReportEntry?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showCopyAllMenu by remember { mutableStateOf(false) }

    fun copyAllReports(mode: String) {
        if (reports.isEmpty()) return
        val formatted = buildString {
            reports.forEachIndexed { idx, entry ->
                val ts = formatReportTimestamp(entry.timestamp)
                val englishLine = "[$ts] ${entry.exceptionName}: ${entry.plainEnglishSummary}"
                val logLine = "$ts | ${entry.type.name} | ${entry.exceptionName} | screen=${entry.screenName} | ${entry.message}\n${entry.fullStackTrace}"
                when (mode) {
                    "english" -> appendLine(englishLine)
                    "log" -> appendLine(logLine)
                    else -> {
                        appendLine(englishLine)
                        appendLine(logLine)
                    }
                }
                if (idx < reports.lastIndex) appendLine("---")
            }
        }.trim()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Glimpse Bug Reports", formatted))
        Toast.makeText(context, "Copied ${reports.size} logs to clipboard", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(reportsVersion) {
        reports = withContext(Dispatchers.IO) {
            CrashReportManager.loadReports(context)
        }
    }

    val crashAccent = Color(0xFFEF4444)
    val issueAccent = Color(0xFFF59E0B)
    val accentBlue = Color(0xFF38BDF8)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        GlassTopBar(
            title = "Bug Report",
            onBackClick = onBackClick,
            actions = {
                Box {
                    IconButton(
                        onClick = { showCopyAllMenu = true },
                        enabled = reports.isNotEmpty()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy All",
                            tint = if (reports.isNotEmpty()) colors.textPrimary else colors.textSecondary.copy(alpha = 0.4f)
                        )
                    }
                    if (showCopyAllMenu) {
                        androidx.compose.ui.window.Dialog(onDismissRequest = { showCopyAllMenu = false }) {
                            val dialogShape = RoundedCornerShape(28.dp)
                            val cardShape = RoundedCornerShape(16.dp)
                            val accent = Color(0xFF34D399)
                            Surface(
                                shape = dialogShape,
                                color = colors.surfaceElevated,
                                tonalElevation = 6.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, colors.cardBorderBrush, dialogShape)
                            ) {
                                Column(
                                    modifier = Modifier.padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.14f))
                                            .border(1.dp, accent.copy(alpha = 0.35f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "Copy Bug Report",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Choose how you want to copy these ${reports.size} logs",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = colors.textSecondary
                                            )
                                        )
                                    }

                                    // 1. English Only
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(cardShape)
                                            .background(colors.cardFillBrush)
                                            .border(1.dp, colors.border, cardShape)
                                            .clickable {
                                                showCopyAllMenu = false
                                                copyAllReports("english")
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "English Only",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary
                                                )
                                            )
                                            Text(
                                                text = "Easy-to-read summary",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = colors.textSecondary
                                                )
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = colors.textSecondary.copy(alpha = 0.7f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    // 2. Log Form
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(cardShape)
                                            .background(colors.cardFillBrush)
                                            .border(1.dp, colors.border, cardShape)
                                            .clickable {
                                                showCopyAllMenu = false
                                                copyAllReports("log")
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Code,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Log Form",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary
                                                )
                                            )
                                            Text(
                                                text = "Raw technical crash details",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = colors.textSecondary
                                                )
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = colors.textSecondary.copy(alpha = 0.7f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    // 3. Both (English + Log) — Highlighted
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(cardShape)
                                            .background(accent.copy(alpha = 0.10f))
                                            .border(1.dp, accent.copy(alpha = 0.55f), cardShape)
                                            .clickable {
                                                showCopyAllMenu = false
                                                copyAllReports("both")
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Both (English + Log)",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary
                                                )
                                            )
                                            Text(
                                                text = "Complete report for debugging",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = colors.textSecondary
                                                )
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = { showCopyAllMenu = false },
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = 8.dp,
                bottom = 36.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Crash & Issue Logs Header Card
            item(key = "crash_logs_header") {
                val cardShape = RoundedCornerShape(AppRadii.cardLarge)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, cardShape)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlassIconRing(
                            icon = Icons.Outlined.BugReport,
                            size = 46.dp,
                            iconSize = 22.dp,
                            tint = if (reports.any { it.type == CrashReportType.CRASH }) crashAccent else accentBlue
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Crash & Issue Logs",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                )
                                if (reports.isNotEmpty()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = accentBlue.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.35f))
                                    ) {
                                        Text(
                                            text = "${reports.size}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = accentBlue,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp
                                            ),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Saved locally on this device • Up to ${CrashReportManager.MAX_REPORTS} recent logs",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = Color(0xFF22C55E),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "100% On-Device • Zero Cloud Upload",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFF22C55E),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                )
                            )
                        }

                        if (reports.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = crashAccent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, crashAccent.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showClearConfirm = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteSweep,
                                        contentDescription = "Clear All",
                                        tint = crashAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Clear All",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = crashAccent,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (reports.isEmpty()) {
                item(key = "empty_crash_logs") {
                    val cardShape = RoundedCornerShape(AppRadii.cardLarge)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(colors.cardFill)
                            .border(1.dp, colors.border, cardShape)
                            .padding(horizontal = 20.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircleOutline,
                            contentDescription = null,
                            tint = Color(0xFF22C55E),
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "No Crash or Issue Logs",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                        Text(
                            text = "If Glimpse encounters an unexpected crash or playback/storage issue, a plain-English explanation and technical log will appear here.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = colors.textSecondary,
                                fontSize = 12.5.sp
                            )
                        )
                    }
                }
            } else {
                items(
                    items = reports,
                    key = { it.id }
                ) { entry ->
                    CrashReportCard(
                        entry = entry,
                        crashAccent = crashAccent,
                        issueAccent = issueAccent,
                        onClick = { selectedReport = entry }
                    )
                }
            }
        }
    }

    selectedReport?.let { activeEntry ->
        CrashReportDetailSheet(
            entry = activeEntry,
            crashAccent = crashAccent,
            issueAccent = issueAccent,
            onCopyLog = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(
                    ClipData.newPlainText("Glimpse Crash Log", activeEntry.toTechnicalShareText())
                )
                Toast.makeText(context, "Technical log copied", Toast.LENGTH_SHORT).show()
            },
            onShareLog = {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Glimpse ${activeEntry.type.badgeLabel}: ${activeEntry.exceptionName}")
                    putExtra(Intent.EXTRA_TEXT, activeEntry.toTechnicalShareText())
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Crash Report"))
            },
            onDeleteEntry = {
                CrashReportManager.deleteReport(context, activeEntry.id)
                selectedReport = null
            },
            onDismiss = { selectedReport = null }
        )
    }

    if (showClearConfirm) {
        val redFill = if (colors.isDark) Color(0xFFE53935) else Color(0xFFD32F2F)
        val redBadgeBg = if (colors.isDark) Color(0xFFE53935).copy(alpha = 0.16f) else Color(0xFFFFEBEE)
        androidx.compose.ui.window.Dialog(onDismissRequest = { showClearConfirm = false }) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = if (colors.isDark) colors.surfaceElevated else Color(0xFFFAFAFC),
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(redBadgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = redFill,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        text = "Clear All Logs?",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        ),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(
                        text = "This permanently removes all ${reports.size} saved crash and issue logs from this device.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = colors.textSecondary,
                            lineHeight = 20.sp
                        ),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showClearConfirm = false },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(
                                text = "Cancel",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Button(
                            onClick = {
                                CrashReportManager.clearAll(context)
                                showClearConfirm = false
                                selectedReport = null
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = redFill),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(
                                text = "Clear All",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CrashReportCard(
    entry: CrashReportEntry,
    crashAccent: Color,
    issueAccent: Color,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(18.dp)
    val badgeColor = if (entry.type == CrashReportType.CRASH) crashAccent else issueAccent
    val formattedTime = remember(entry.timestamp) {
        formatReportTimestamp(entry.timestamp)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFill)
            .border(1.dp, colors.border, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                Surface(
                    shape = CircleShape,
                    color = badgeColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = entry.type.badgeLabel.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = badgeColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Text(
                        text = entry.screenName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.5.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                    )
                }
            }

            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            )
        }

        Text(
            text = entry.exceptionName,
            style = MaterialTheme.typography.titleSmall.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = entry.plainEnglishSummary,
            style = MaterialTheme.typography.bodySmall.copy(
                color = colors.textSecondary,
                fontSize = 12.5.sp,
                lineHeight = 17.sp
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CrashReportDetailSheet(
    entry: CrashReportEntry,
    crashAccent: Color,
    issueAccent: Color,
    onCopyLog: () -> Unit,
    onShareLog: () -> Unit,
    onDeleteEntry: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(entry.id) { mutableStateOf(BugReportDetailTab.NORMAL_ENGLISH) }
    val badgeColor = if (entry.type == CrashReportType.CRASH) crashAccent else issueAccent

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceElevated,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Header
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
                    Surface(
                        shape = CircleShape,
                        color = badgeColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = entry.type.badgeLabel.uppercase(Locale.US),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = badgeColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            ),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = entry.exceptionName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onDeleteEntry) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete log",
                        tint = colors.textSecondary
                    )
                }
            }

            // 2-Tab Segmented Toggle: Normal English | Log Form
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BugReportDetailTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) colors.primaryButtonFill else Color.Transparent
                            )
                            .clickable { selectedTab = tab }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (isSelected) colors.primaryButtonContent else colors.textSecondary,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp
                            )
                        )
                    }
                }
            }

            when (selectedTab) {
                BugReportDetailTab.NORMAL_ENGLISH -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.cardFill)
                            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "What Happened",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = colors.textSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = entry.plainEnglishSummary,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 22.sp
                            )
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.cardFill)
                            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReportInfoRow("Screen", entry.screenName)
                        HorizontalDivider(color = colors.border)
                        ReportInfoRow("Date & Time", formatReportTimestamp(entry.timestamp))
                        HorizontalDivider(color = colors.border)
                        ReportInfoRow("App Version", entry.appVersion)
                        HorizontalDivider(color = colors.border)
                        ReportInfoRow("Device", entry.deviceModel)
                        HorizontalDivider(color = colors.border)
                        ReportInfoRow("Android OS", entry.androidVersion)
                    }
                }

                BugReportDetailTab.LOG_FORM -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 320.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (colors.isDark) Color(0xFF07070A) else Color(0xFFF3F4F6))
                            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = entry.toTechnicalShareText(),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = colors.textPrimary
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCopyLog,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy", color = colors.textPrimary)
                        }
                        Button(
                            onClick = onShareLog,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonFill,
                                contentColor = colors.primaryButtonContent
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportInfoRow(label: String, value: String) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatReportTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Unknown time"
    val fmt = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
    return fmt.format(Date(timestampMs))
}
