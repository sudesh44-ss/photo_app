package com.example.photo.ui.screens.collections

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.PersonCluster
import com.example.photo.engine.ai.FaceClusteringEngine
import com.example.photo.ui.theme.LocalAppColors

/**
 * Frosted Liquid Glass bottom sheet for configuring or updating the pinned `My Face` (`Me`) slot:
 * 1. Pick directly from existing on-device detected face clusters.
 * 2. Choose a reference photo from the device Gallery (`PickVisualMedia`).
 * 3. Take a quick live Selfie (`TakePicturePreview`) matched at cosine >= 0.68 or saved as a new cluster.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyFaceSetupSheet(
    visible: Boolean,
    allPeople: List<PersonCluster>,
    currentMyFaceId: Long?,
    onDismiss: () -> Unit,
    onSelectExistingCluster: (Long) -> Unit,
    onEnrollFromUri: (Uri, (FaceClusteringEngine.MyFaceEnrollmentResult) -> Unit) -> Unit,
    onEnrollFromBitmap: (Bitmap, (FaceClusteringEngine.MyFaceEnrollmentResult) -> Unit) -> Unit,
    onUnpinMyFace: (() -> Unit)? = null
) {
    if (!visible) return

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val sheetBg = if (!isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF0A0A0D) else colors.surfaceElevated
    val cardBg = if (!isDark) Color(0xFFF3F4F6) else Color(0xFF14151A)
    val cardBorder = if (!isDark) Color(0x18000000) else Color(0x28FFFFFF)
    val accentBlue = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)

    var isProcessing by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }

    val handleEnrollmentResult: (FaceClusteringEngine.MyFaceEnrollmentResult) -> Unit = { result ->
        isProcessing = false
        when (result) {
            is FaceClusteringEngine.MyFaceEnrollmentResult.MatchedExisting -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                Toast.makeText(context, "Matched your face & pinned as Me", Toast.LENGTH_SHORT).show()
                onDismiss()
            }
            is FaceClusteringEngine.MyFaceEnrollmentResult.CreatedNew -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                Toast.makeText(context, "Saved My Face profile", Toast.LENGTH_SHORT).show()
                onDismiss()
            }
            FaceClusteringEngine.MyFaceEnrollmentResult.NoFaceDetected -> {
                statusError = "No clear face detected. Please try a well-lit front photo or pick a face below."
            }
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            statusError = null
            isProcessing = true
            onEnrollFromUri(uri, handleEnrollmentResult)
        }
    }

    val selfieLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            statusError = null
            isProcessing = true
            onEnrollFromBitmap(bitmap, handleEnrollmentResult)
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accentBlue.copy(alpha = 0.14f))
                        .border(1.dp, accentBlue.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Face,
                        contentDescription = null,
                        tint = accentBlue,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (currentMyFaceId != null) "Update My Face" else "Set Up My Face",
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Pin yourself at Slot #1 and search with \"Me\" or \"My photos\"",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 2
                    )
                }
            }

            // Gallery + Quick Selfie action tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MyFaceEnrollmentOptionCard(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = "Choose Photo",
                    subtitle = "From Gallery",
                    accent = accentBlue,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    textPrimary = colors.textPrimary,
                    textSecondary = colors.textSecondary,
                    enabled = !isProcessing,
                    onClick = {
                        statusError = null
                        runCatching {
                            galleryPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }.onFailure {
                            statusError = "Could not open photo picker."
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                MyFaceEnrollmentOptionCard(
                    icon = Icons.Outlined.PhotoCamera,
                    title = "Quick Selfie",
                    subtitle = "Scan now",
                    accent = accentBlue,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    textPrimary = colors.textPrimary,
                    textSecondary = colors.textSecondary,
                    enabled = !isProcessing,
                    onClick = {
                        statusError = null
                        runCatching {
                            selfieLauncher.launch(null)
                        }.onFailure {
                            statusError = "Camera unavailable on this device."
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (isProcessing) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accentBlue.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = accentBlue
                        )
                        Text(
                            text = "Matching face embedding on-device...",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            statusError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFEF4444).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        color = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            if (allPeople.isNotEmpty()) {
                Text(
                    text = "Or pick from detected people (${allPeople.size})",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 2.dp)
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    items(allPeople, key = { it.personId }) { person ->
                        val isSelected = person.personId == currentMyFaceId
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !isProcessing) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSelectExistingCluster(person.personId)
                                    onDismiss()
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                PersonCircularAvatar(
                                    avatarPath = person.effectiveAvatarPath,
                                    fallbackItem = person.coverItem,
                                    sizeDp = 58
                                )
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(CircleShape)
                                            .border(2.5.dp, accentBlue, CircleShape)
                                    )
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(accentBlue)
                                            .border(1.5.dp, sheetBg, CircleShape)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected as Me",
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = person.name?.takeIf { it.isNotBlank() } ?: "${person.count} photos",
                                color = if (isSelected) accentBlue else colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            if (currentMyFaceId != null && onUnpinMyFace != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        enabled = !isProcessing,
                        onClick = {
                            onUnpinMyFace()
                            onDismiss()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Unpin My Face",
                            color = Color(0xFFEF4444),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MyFaceEnrollmentOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    cardBg: Color,
    cardBorder: Color,
    textPrimary: Color,
    textSecondary: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(cardBorder, cardBorder.copy(alpha = 0.5f)))
        ),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
