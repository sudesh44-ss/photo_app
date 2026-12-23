package com.example.photo.ui.screens.settings

import android.content.ContentValues
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.storage.SpaceManagerEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors
import java.util.Locale

enum class StorageSourceBucket(val label: String, val accentColor: Color) {
    CAMERA("Camera", Color(0xFF38BDF8)),
    WHATSAPP("WhatsApp", Color(0xFF34D399)),
    INSTAGRAM("Instagram", Color(0xFFF472B6)),
    SCREENSHOTS("Screenshots", Color(0xFFA78BFA)),
    DOWNLOADS("Downloads", Color(0xFFFBBF24))
}

data class SourceHabitStat(
    val source: StorageSourceBucket,
    val totalBytes: Long,
    val itemCount: Int,
    val weeklyAddedBytes: Long,
    val fraction: Float
)

data class StorageHabitSummary(
    val sourceStats: List<SourceHabitStat>,
    val totalWeeklyGrowthBytes: Long,
    val archiveOtpPaymentsIds: Set<Long>,
    val duplicateWhatsappIds: Set<Long>
)

/**
 * Computes per-source storage habits (`Camera`, `WhatsApp`, `Instagram`, `Screenshots`, `Downloads`),
 * 7-day weekly growth deltas, and matching 1-Tap Auto-Clean rule target sets.
 */
object StorageHabitAnalyzer {

    private const val ONE_WEEK_MS = 7L * 24L * 60L * 60L * 1000L
    private const val THIRTY_DAYS_MS = 30L * 24L * 60L * 60L * 1000L

    fun effectiveTimeMs(item: ScreenshotItem): Long {
        val raw = item.originalDateTaken ?: item.dateAdded
        return if (raw in 1L..9_999_999_999L) raw * 1000L else raw
    }

    fun classifySource(item: ScreenshotItem): StorageSourceBucket {
        val path = "${item.filePath} ${item.relativePathOrBucket()}".lowercase(Locale.US)
        return when {
            path.contains("whatsapp") -> StorageSourceBucket.WHATSAPP
            path.contains("instagram") -> StorageSourceBucket.INSTAGRAM
            item.isScreenshot || path.contains("screenshot") -> StorageSourceBucket.SCREENSHOTS
            path.contains("download") -> StorageSourceBucket.DOWNLOADS
            else -> StorageSourceBucket.CAMERA
        }
    }

    private fun ScreenshotItem.relativePathOrBucket(): String =
        "${originalRelativePath.orEmpty()} ${bucketName.orEmpty()}"

    fun computeHabitSummary(
        items: List<ScreenshotItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): StorageHabitSummary {
        val active = items.filter { !it.isRecycled && !it.isHidden }
        val weekCutoff = nowMillis - ONE_WEEK_MS
        val thirtyDaysCutoff = nowMillis - THIRTY_DAYS_MS

        val bytesBySource = LinkedHashMap<StorageSourceBucket, Long>()
        val countBySource = LinkedHashMap<StorageSourceBucket, Int>()
        val weeklyBySource = LinkedHashMap<StorageSourceBucket, Long>()

        val otpArchiveIds = LinkedHashSet<Long>()
        val whatsappDupIds = LinkedHashSet<Long>()
        val seenWhatsappHashes = LinkedHashMap<String, Long>()

        for (item in active) {
            val src = classifySource(item)
            val sz = item.sizeBytes.coerceAtLeast(0L)
            bytesBySource[src] = (bytesBySource[src] ?: 0L) + sz
            countBySource[src] = (countBySource[src] ?: 0) + 1

            val ts = effectiveTimeMs(item)
            if (ts >= weekCutoff) {
                weeklyBySource[src] = (weeklyBySource[src] ?: 0L) + sz
            }

            // Rule 1: Old OTP / Payment Screenshots > 30 days
            if (!item.isArchived && item.isScreenshot && ts in 1L..thirtyDaysCutoff) {
                val cat = item.categoryId?.lowercase().orEmpty()
                val ocr = item.ocrText?.lowercase().orEmpty()
                val isPaymentOrOtp = cat in setOf("receipts", "receipts_upi", "upi", "payments", "bills") ||
                    ocr.contains("otp") || ocr.contains("upi") || ocr.contains("utr") ||
                    ocr.contains("one time password") || ocr.contains("paid ₹")
                if (isPaymentOrOtp) {
                    otpArchiveIds += item.id
                }
            }

            // Rule 2: Duplicate WhatsApp forwards (matching hash within WhatsApp bucket)
            if (src == StorageSourceBucket.WHATSAPP) {
                val hashKey = item.sha256Hash?.takeIf { it.isNotBlank() }
                    ?: item.dhash?.takeIf { it.isNotBlank() }
                if (hashKey != null) {
                    if (seenWhatsappHashes.containsKey(hashKey)) {
                        whatsappDupIds += item.id
                    } else {
                        seenWhatsappHashes[hashKey] = item.id
                    }
                } else if (item.isDuplicate) {
                    whatsappDupIds += item.id
                }
            }
        }

        val totalAll = bytesBySource.values.sum().coerceAtLeast(1L)
        val stats = StorageSourceBucket.entries.map { bucket ->
            val total = bytesBySource[bucket] ?: 0L
            SourceHabitStat(
                source = bucket,
                totalBytes = total,
                itemCount = countBySource[bucket] ?: 0,
                weeklyAddedBytes = weeklyBySource[bucket] ?: 0L,
                fraction = (total.toFloat() / totalAll.toFloat()).coerceIn(0f, 1f)
            )
        }.sortedByDescending { it.totalBytes }

        return StorageHabitSummary(
            sourceStats = stats,
            totalWeeklyGrowthBytes = weeklyBySource.values.sum(),
            archiveOtpPaymentsIds = otpArchiveIds,
            duplicateWhatsappIds = whatsappDupIds
        )
    }

    fun loadRuleEnabled(context: Context, ruleKey: String, defaultEnabled: Boolean = true): Boolean {
        return runCatching {
            val db = PhotoDatabaseHelper.getInstance(context).readableDatabase
            db.rawQuery(
                "SELECT is_enabled FROM storage_habit_rules WHERE rule_key = ? LIMIT 1;",
                arrayOf(ruleKey)
            ).use { c ->
                if (c.moveToFirst()) c.getInt(0) == 1 else defaultEnabled
            }
        }.getOrDefault(defaultEnabled)
    }

    fun saveRuleEnabled(context: Context, ruleKey: String, enabled: Boolean) {
        runCatching {
            val db = PhotoDatabaseHelper.getInstance(context).writableDatabase
            val cv = ContentValues().apply {
                put("rule_key", ruleKey)
                put("is_enabled", if (enabled) 1 else 0)
                put("updated_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict(
                "storage_habit_rules",
                null,
                cv,
                android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }
}

/**
 * Frosted Liquid Glass `Habit Insights` Card displayed in Space Manager showing per-source
 * breakdown, weekly growth stats, and executable 1-Tap Auto-Clean Rules.
 */
@Composable
fun StorageHabitInsightsCard(
    items: List<ScreenshotItem>,
    onArchiveOtpScreenshots: (Set<Long>) -> Unit,
    onTrashDuplicateWhatsapp: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current

    val summary = remember(items) {
        StorageHabitAnalyzer.computeHabitSummary(items)
    }

    var ruleArchiveOtp by remember { mutableStateOf(true) }
    var ruleCleanWhatsapp by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        ruleArchiveOtp = StorageHabitAnalyzer.loadRuleEnabled(context, "archive_old_otp_payments", true)
        ruleCleanWhatsapp = StorageHabitAnalyzer.loadRuleEnabled(context, "clean_dup_whatsapp", true)
    }

    val activeCleanCount = (if (ruleArchiveOtp) summary.archiveOtpPaymentsIds.size else 0) +
        (if (ruleCleanWhatsapp) summary.duplicateWhatsappIds.size else 0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadii.lg))
            .background(colors.cardFill)
            .border(1.dp, colors.border, RoundedCornerShape(AppRadii.lg))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Insights,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Habit Insights",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "+${SpaceManagerEngine.formatSpaceSize(summary.totalWeeklyGrowthBytes)} added past 7 days",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    )
                }
            }
        }

        // Source Breakdown Bars
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            summary.sourceStats.forEach { stat ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${stat.source.label} (${stat.itemCount})",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        Text(
                            text = "${SpaceManagerEngine.formatSpaceSize(stat.totalBytes)}" +
                                if (stat.weeklyAddedBytes > 0L) " (+${SpaceManagerEngine.formatSpaceSize(stat.weeklyAddedBytes)}/wk)" else "",
                            style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(stat.fraction.coerceAtLeast(if (stat.itemCount > 0) 0.03f else 0f))
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(stat.source.accentColor)
                        )
                    }
                }
            }
        }

        // Toggleable Auto-Clean Rules
        HabitRuleToggleRow(
            title = "Archive OTP & Payment Screenshots > 30d",
            matchCount = summary.archiveOtpPaymentsIds.size,
            checked = ruleArchiveOtp,
            onCheckedChange = { enabled ->
                ruleArchiveOtp = enabled
                StorageHabitAnalyzer.saveRuleEnabled(context, "archive_old_otp_payments", enabled)
            }
        )
        HabitRuleToggleRow(
            title = "Clean Duplicate WhatsApp Forwards",
            matchCount = summary.duplicateWhatsappIds.size,
            checked = ruleCleanWhatsapp,
            onCheckedChange = { enabled ->
                ruleCleanWhatsapp = enabled
                StorageHabitAnalyzer.saveRuleEnabled(context, "clean_dup_whatsapp", enabled)
            }
        )

        var showAutoCleanConfirm by remember { mutableStateOf(false) }

        Button(
            enabled = activeCleanCount > 0,
            onClick = { showAutoCleanConfirm = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primaryButtonFill,
                contentColor = colors.primaryButtonContent
            )
        ) {
            Icon(Icons.Outlined.AutoDelete, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (activeCleanCount > 0) "Run 1-Tap Auto-Clean ($activeCleanCount items)" else "All Habit Rules Clean",
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }

        if (showAutoCleanConfirm) {
            val accentRed = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
            val badgeBg = accentRed.copy(alpha = if (colors.isDark) 0.16f else 0.10f)
            androidx.compose.ui.window.Dialog(onDismissRequest = { showAutoCleanConfirm = false }) {
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = if (colors.isDark) colors.surfaceElevated else Color(0xFFFAFAFC),
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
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
                                .background(badgeBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoDelete,
                                contentDescription = null,
                                tint = accentRed,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = "Run Auto-Clean Rules?",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Based on your enabled rules, $activeCleanCount item${if (activeCleanCount == 1) "" else "s"} will be processed:",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    lineHeight = 18.sp
                                )
                            )
                            if (ruleArchiveOtp && summary.archiveOtpPaymentsIds.isNotEmpty()) {
                                Text(
                                    text = "• ${summary.archiveOtpPaymentsIds.size} OTP & Payment Screenshots (>30d) will be moved to Archive",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 18.sp
                                    )
                                )
                            }
                            if (ruleCleanWhatsapp && summary.duplicateWhatsappIds.isNotEmpty()) {
                                Text(
                                    text = "• ${summary.duplicateWhatsappIds.size} Duplicate WhatsApp Forwards will be moved to Recycle Bin",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 18.sp
                                    )
                                )
                            }
                            Text(
                                text = "You can restore them anytime.",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFF34D399),
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = { showAutoCleanConfirm = false },
                                shape = RoundedCornerShape(50),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Cancel", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    showAutoCleanConfirm = false
                                    if (ruleArchiveOtp && summary.archiveOtpPaymentsIds.isNotEmpty()) {
                                        onArchiveOtpScreenshots(summary.archiveOtpPaymentsIds)
                                    }
                                    if (ruleCleanWhatsapp && summary.duplicateWhatsappIds.isNotEmpty()) {
                                        onTrashDuplicateWhatsapp(summary.duplicateWhatsappIds)
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonFill,
                                    contentColor = colors.primaryButtonContent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Confirm & Clean", fontWeight = FontWeight.SemiBold, maxLines = 1, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitRuleToggleRow(
    title: String,
    matchCount: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceElevated.copy(alpha = 0.7f))
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = if (matchCount == 0) "No pending items" else "$matchCount items eligible",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (matchCount > 0) Color(0xFF34D399) else colors.textMuted,
                    fontSize = 10.sp
                )
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
