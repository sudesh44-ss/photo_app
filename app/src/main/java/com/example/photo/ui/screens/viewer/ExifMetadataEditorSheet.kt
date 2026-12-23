package com.example.photo.ui.screens.viewer

import android.app.Activity
import com.example.photo.ui.components.GlimpseDatePickerDialog
import com.example.photo.ui.components.GlimpseTimePickerDialog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.viewer.ExifMetadataEditor
import com.example.photo.engine.viewer.ExifUpdateResult
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Interactive Frosted Liquid Glass Modal Sheet for editing `Date Taken` (`EXIF DateTimeOriginal`)
 * and editing or stripping GPS coordinates for a single photo/video or batch selection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExifMetadataEditorSheet(
    items: List<ScreenshotItem>,
    onUpdated: (updatedCount: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val lead = items.firstOrNull() ?: return

    var editedDateMs by remember(lead.id) { mutableLongStateOf(lead.originalDateTaken ?: lead.dateAdded) }
    var latInput by remember(lead.id) { mutableStateOf("") }
    var lonInput by remember(lead.id) { mutableStateOf("") }
    var locationLabelInput by remember(lead.id) { mutableStateOf(lead.locationName.orEmpty()) }
    var stripGps by remember(lead.id) { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(lead.id) {
        val snap = ExifMetadataEditor.readSnapshot(context, lead)
        editedDateMs = snap.dateTakenMs
        snap.latitude?.let { latInput = String.format(Locale.US, "%.5f", it) }
        snap.longitude?.let { lonInput = String.format(Locale.US, "%.5f", it) }
        if (!snap.locationLabel.isNullOrBlank()) locationLabelInput = snap.locationLabel
    }

    fun submitUpdate() {
        isSaving = true
        scope.launch {
            val parsedLat = latInput.trim().toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
            val parsedLon = lonInput.trim().toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
            when (
                val res = ExifMetadataEditor.applyMetadataUpdate(
                    context = context,
                    items = items,
                    newDateTakenMs = editedDateMs,
                    latitude = if (stripGps) null else parsedLat,
                    longitude = if (stripGps) null else parsedLon,
                    stripGps = stripGps,
                    customLocationName = if (stripGps) null else locationLabelInput.takeIf { it.isNotBlank() }
                )
            ) {
                is ExifUpdateResult.Success -> {
                    isSaving = false
                    Toast.makeText(
                        context,
                        "Updated metadata for ${res.updatedCount} item(s)",
                        Toast.LENGTH_SHORT
                    ).show()
                    onUpdated(res.updatedCount)
                }
                is ExifUpdateResult.RequiresWritePermission -> {
                    isSaving = false
                    Toast.makeText(context, "Grant media edit permission to update EXIF", Toast.LENGTH_SHORT).show()
                }
                is ExifUpdateResult.Failure -> {
                    isSaving = false
                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val writePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            submitUpdate()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (items.size > 1) "Batch Edit Date & Location (${items.size} items)" else "Edit Date & Location",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Fixes Date Taken in EXIF + MediaStore & edits or strips GPS coordinates.",
                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
            )

            // Date & Time Picker Card
            val displayFmt = remember { SimpleDateFormat("EEE, dd MMM yyyy • hh:mm a", Locale.getDefault()) }
            val timeSubtitleFmt = remember { SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()) }
            var showCustomDatePicker by remember { mutableStateOf(false) }
            var showCustomTimePicker by remember { mutableStateOf(false) }
            var pendingPickedDateMs by remember { mutableLongStateOf(editedDateMs) }

            if (showCustomDatePicker) {
                val cal = Calendar.getInstance().apply { timeInMillis = editedDateMs }
                GlimpseDatePickerDialog(
                    initialYear = cal.get(Calendar.YEAR),
                    initialMonthZeroBased = cal.get(Calendar.MONTH),
                    initialDayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
                    confirmLabel = "Next",
                    onDismiss = { showCustomDatePicker = false },
                    onDateSelected = { y, m, d ->
                        val nextCal = Calendar.getInstance().apply {
                            timeInMillis = editedDateMs
                            set(Calendar.YEAR, y)
                            set(Calendar.MONTH, m)
                            set(Calendar.DAY_OF_MONTH, d)
                        }
                        pendingPickedDateMs = nextCal.timeInMillis
                        showCustomDatePicker = false
                        showCustomTimePicker = true
                    }
                )
            }

            if (showCustomTimePicker) {
                val cal = Calendar.getInstance().apply { timeInMillis = pendingPickedDateMs }
                GlimpseTimePickerDialog(
                    initialHour24 = cal.get(Calendar.HOUR_OF_DAY),
                    initialMinute = cal.get(Calendar.MINUTE),
                    dateSubtitle = timeSubtitleFmt.format(Date(pendingPickedDateMs)),
                    onDismiss = { showCustomTimePicker = false },
                    onTimeSelected = { hr, min ->
                        val finalCal = Calendar.getInstance().apply {
                            timeInMillis = pendingPickedDateMs
                            set(Calendar.HOUR_OF_DAY, hr)
                            set(Calendar.MINUTE, min)
                        }
                        editedDateMs = finalCal.timeInMillis
                        showCustomTimePicker = false
                    }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                    .clickable { showCustomDatePicker = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Date & Time Taken", style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary))
                    Text(displayFmt.format(Date(editedDateMs)), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                }
                Text("Change", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            // Strip GPS Privacy Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                    .clickable { stripGps = !stripGps }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (stripGps) Icons.Outlined.LocationOff else Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = if (stripGps) Color(0xFFF87171) else colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text("Strip GPS Coordinates", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text("Remove exact location tags from EXIF & Places", style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary, fontSize = 11.sp))
                    }
                }
                Switch(checked = stripGps, onCheckedChange = { stripGps = it })
            }

            if (!stripGps) {
                OutlinedTextField(
                    value = locationLabelInput,
                    onValueChange = { locationLabelInput = it },
                    label = { Text("Place / City Label (e.g., New Delhi, India)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = latInput,
                        onValueChange = { latInput = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lonInput,
                        onValueChange = { lonInput = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = !isSaving,
                    onClick = {
                        isSaving = true
                        scope.launch {
                            val parsedLat = latInput.trim().toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
                            val parsedLon = lonInput.trim().toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
                            when (
                                val res = ExifMetadataEditor.applyMetadataUpdate(
                                    context = context,
                                    items = items,
                                    newDateTakenMs = editedDateMs,
                                    latitude = if (stripGps) null else parsedLat,
                                    longitude = if (stripGps) null else parsedLon,
                                    stripGps = stripGps,
                                    customLocationName = if (stripGps) null else locationLabelInput.takeIf { it.isNotBlank() }
                                )
                            ) {
                                is ExifUpdateResult.Success -> {
                                    isSaving = false
                                    Toast.makeText(context, "Saved EXIF updates (${res.updatedCount})", Toast.LENGTH_SHORT).show()
                                    onUpdated(res.updatedCount)
                                }
                                is ExifUpdateResult.RequiresWritePermission -> {
                                    isSaving = false
                                    writePermLauncher.launch(IntentSenderRequest.Builder(res.intentSender).build())
                                }
                                is ExifUpdateResult.Failure -> {
                                    isSaving = false
                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primaryButtonFill, contentColor = colors.primaryButtonContent)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Save Metadata", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
