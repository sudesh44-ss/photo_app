package com.example.photo.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditLocationAlt
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.ingestion.BatchDateEditMode
import com.example.photo.engine.ingestion.BatchMetadataEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Frosted Liquid Glass `⋮` Multi-Select Overflow Menu (`100518.jpg`):
 * 1. `Edit date & time`
 * 2. `Edit location`
 * 3. `Move to Archive` (or `Unarchive`)
 * 4. `Move to Locked Folder` (or `Restore from Vault`)
 * Plus quick `Select all / Deselect all` convenience option.
 */
@Composable
fun MultiSelectOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isArchiveMode: Boolean,
    isHiddenMode: Boolean,
    allSelected: Boolean,
    onEditDateTimeClick: () -> Unit,
    onEditLocationClick: () -> Unit,
    onArchiveClick: () -> Unit,
    onLockedFolderClick: () -> Unit,
    onWatermarkClick: () -> Unit = {},
    onSelectAllToggle: () -> Unit
) {
    val colors = LocalAppColors.current
    val menuBg = if (colors.isDark) Color(0xF5121318) else colors.background

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier
            .background(menuBg)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
    ) {
        DropdownMenuItem(
            text = {
                Text(
                    "Edit date & time",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            },
            leadingIcon = {
                Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
            },
            onClick = {
                onDismiss()
                onEditDateTimeClick()
            }
        )
        DropdownMenuItem(
            text = {
                Text(
                    "Edit location",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            },
            leadingIcon = {
                Icon(Icons.Outlined.EditLocationAlt, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
            },
            onClick = {
                onDismiss()
                onEditLocationClick()
            }
        )
        DropdownMenuItem(
            text = {
                Text(
                    if (isArchiveMode) "Unarchive" else "Move to Archive",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = if (isArchiveMode) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(19.dp)
                )
            },
            onClick = {
                onDismiss()
                onArchiveClick()
            }
        )
        DropdownMenuItem(
            text = {
                Text(
                    if (isHiddenMode) "Restore from Locked Folder" else "Move to Locked Folder",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = if (isHiddenMode) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(19.dp)
                )
            },
            onClick = {
                onDismiss()
                onLockedFolderClick()
            }
        )
        DropdownMenuItem(
            text = {
                Text(
                    "Watermark Studio",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            },
            leadingIcon = {
                Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
            },
            onClick = {
                onDismiss()
                onWatermarkClick()
            }
        )
        HorizontalDivider(color = colors.border)
        DropdownMenuItem(
            text = {
                Text(
                    if (allSelected) "Deselect all" else "Select all",
                    color = colors.textSecondary,
                    fontWeight = FontWeight.Medium
                )
            },
            leadingIcon = {
                Icon(Icons.Outlined.SelectAll, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(19.dp))
            },
            onClick = {
                onDismiss()
                onSelectAllToggle()
            }
        )
    }
}

/**
 * Batch Date & Time editor supporting both:
 * - "Set exact date & time"
 * - "Shift dates by offset" (days + hours +/- stepper)
 */
@Composable
fun BatchDateTimeDialog(
    selectedItems: List<ScreenshotItem>,
    onApply: (mode: BatchDateEditMode, exactEpochMs: Long, shiftOffsetMs: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val baseItem = selectedItems.firstOrNull()
    val rawInitialMs = baseItem?.originalDateTaken?.takeIf { it > 0L }
        ?: baseItem?.dateAdded?.takeIf { it > 0L }
        ?: System.currentTimeMillis()
    val initialEpochMs = if (rawInitialMs in 1L..9_999_999_999L) rawInitialMs * 1000L else rawInitialMs

    var mode by remember { mutableStateOf(BatchDateEditMode.EXACT) }

    val initCal = remember(initialEpochMs) {
        Calendar.getInstance().apply { timeInMillis = initialEpochMs }
    }
    var yearStr by remember { mutableStateOf(initCal.get(Calendar.YEAR).toString()) }
    var monthStr by remember { mutableStateOf((initCal.get(Calendar.MONTH) + 1).toString().padStart(2, '0')) }
    var dayStr by remember { mutableStateOf(initCal.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')) }
    var hourStr by remember { mutableStateOf(initCal.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')) }
    var minuteStr by remember { mutableStateOf(initCal.get(Calendar.MINUTE).toString().padStart(2, '0')) }

    var shiftDays by remember { mutableIntStateOf(0) }
    var shiftHours by remember { mutableIntStateOf(0) }

    val computedExactMs = remember(yearStr, monthStr, dayStr, hourStr, minuteStr) {
        val c = Calendar.getInstance()
        c.set(
            (yearStr.toIntOrNull() ?: initCal.get(Calendar.YEAR)).coerceIn(1970, 2100),
            ((monthStr.toIntOrNull() ?: 1) - 1).coerceIn(0, 11),
            (dayStr.toIntOrNull() ?: 1).coerceIn(1, 31),
            (hourStr.toIntOrNull() ?: 0).coerceIn(0, 23),
            (minuteStr.toIntOrNull() ?: 0).coerceIn(0, 59),
            0
        )
        c.timeInMillis
    }
    val shiftOffsetMs = (shiftDays * 86_400_000L) + (shiftHours * 3_600_000L)
    val previewMs = BatchMetadataEngine.computeAdjustedTimestampMs(
        originalMs = initialEpochMs,
        mode = mode,
        exactEpochMs = computedExactMs,
        shiftOffsetMs = shiftOffsetMs
    )
    val previewFormatter = remember { SimpleDateFormat("EEE, MMM d, yyyy • h:mm a", Locale.getDefault()) }

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (colors.isDark) Color(0xFF141416) else colors.background,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.CalendarMonth, null, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                Text(
                    text = "Edit date & time (${selectedItems.size})",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Segmented mode toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        BatchDateEditMode.EXACT to "Set exact",
                        BatchDateEditMode.SHIFT to "Shift by offset"
                    ).forEach { (m, label) ->
                        val selected = mode == m
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (selected) colors.primaryButtonFill else Color.Transparent)
                                .clickable { mode = m }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) colors.primaryButtonContent else colors.textSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }

                if (mode == BatchDateEditMode.EXACT) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = yearStr,
                            onValueChange = { if (it.length <= 4) yearStr = it.filter(Char::isDigit) },
                            label = { Text("Year") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        OutlinedTextField(
                            value = monthStr,
                            onValueChange = { if (it.length <= 2) monthStr = it.filter(Char::isDigit) },
                            label = { Text("MM") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dayStr,
                            onValueChange = { if (it.length <= 2) dayStr = it.filter(Char::isDigit) },
                            label = { Text("DD") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hourStr,
                            onValueChange = { if (it.length <= 2) hourStr = it.filter(Char::isDigit) },
                            label = { Text("Hour (0-23)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minuteStr,
                            onValueChange = { if (it.length <= 2) minuteStr = it.filter(Char::isDigit) },
                            label = { Text("Min") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    StepperOffsetRow(
                        label = "Shift Days",
                        value = shiftDays,
                        unitSuffix = "d",
                        onStep = { shiftDays += it }
                    )
                    StepperOffsetRow(
                        label = "Shift Hours",
                        value = shiftHours,
                        unitSuffix = "h",
                        onStep = { shiftHours += it }
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Column {
                        Text("Preview", color = colors.textSecondary, fontSize = 11.sp)
                        Text(
                            text = previewFormatter.format(Date(previewMs)),
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(mode, computedExactMs, shiftOffsetMs) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent
                )
            ) {
                Text("Apply", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun StepperOffsetRow(
    label: String,
    value: Int,
    unitSuffix: String,
    onStep: (Int) -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = colors.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(-7, -1, 1, 7).forEach { delta ->
                val txt = if (delta > 0) "+$delta$unitSuffix" else "$delta$unitSuffix"
                Surface(
                    onClick = { onStep(delta) },
                    shape = CircleShape,
                    color = colors.cardFill,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Text(
                        text = txt,
                        color = colors.textPrimary,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
            Text(
                text = if (value >= 0) "+$value$unitSuffix" else "$value$unitSuffix",
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}

/**
 * Enhanced Batch Location + GPS EXIF editor supporting both searchable place names
 * and optional Latitude, Longitude coordinates (`ExifInterface.setLatLong`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchLocationExifDialog(
    selectedCount: Int,
    existingPlaces: List<String>,
    onApplyLocation: (placeName: String?, latLng: Pair<Double, Double>?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    var locationInput by remember { mutableStateOf("") }
    var coordsInput by remember { mutableStateOf("") }
    val suggestedPlaces = remember(existingPlaces) {
        (existingPlaces + listOf("Home", "Work", "Travel")).distinct().take(10)
    }

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (colors.isDark) Color(0xFF141416) else colors.background,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.EditLocationAlt, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Edit location ($selectedCount)", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = locationInput,
                    onValueChange = { locationInput = it },
                    label = { Text("City, Place or Tag") },
                    placeholder = { Text("e.g., Shahdol, Rewa, Campus") },
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadii.card),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.textPrimary,
                        unfocusedBorderColor = colors.border,
                        cursorColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = coordsInput,
                    onValueChange = { coordsInput = it },
                    label = { Text("GPS Latitude, Longitude (optional)") },
                    placeholder = { Text("e.g., 23.3000, 81.3600") },
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadii.card),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.textPrimary,
                        unfocusedBorderColor = colors.border,
                        cursorColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (suggestedPlaces.isNotEmpty()) {
                    Text("Places & Quick Tags", color = colors.textSecondary, fontSize = 12.sp)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestedPlaces.forEach { place ->
                            val selected = locationInput.equals(place, ignoreCase = true)
                            Surface(
                                shape = CircleShape,
                                color = if (selected) colors.primaryButtonFill else colors.cardFill,
                                border = BorderStroke(1.dp, if (selected) colors.primaryButtonFill else colors.border),
                                modifier = Modifier.clickable { locationInput = place }
                            ) {
                                Text(
                                    text = place,
                                    color = if (selected) colors.primaryButtonContent else colors.textPrimary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val parsedCoords = BatchMetadataEngine.parseCoordinatesOrNull(coordsInput)
            Button(
                enabled = locationInput.isNotBlank() || parsedCoords != null,
                onClick = {
                    val cleanName = locationInput.trim().takeIf { it.isNotEmpty() }
                        ?: parsedCoords?.let { String.format(Locale.US, "%.4f, %.4f", it.first, it.second) }
                    onApplyLocation(cleanName, parsedCoords)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent
                )
            ) {
                Text("Save Location", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onApplyLocation(null, null) }) {
                    Text("Clear", color = Color(0xFFF87171))
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        }
    )
}
