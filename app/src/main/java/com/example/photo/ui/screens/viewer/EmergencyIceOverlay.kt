package com.example.photo.ui.screens.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.MedicalInformation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.photo.engine.security.AuthenticityVerdict
import com.example.photo.engine.security.AuthenticityVerificationReport
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.GlassToggle
import kotlinx.coroutines.launch

/**
 * Compact `+ Emergency Info` pill displayed alongside the Safe-View Lock badge so responders
 * can view ONLY designated Emergency ICE cards without unlocking the rest of the gallery.
 */
@Composable
fun SafeViewEmergencyInfoPill(
    visible: Boolean,
    iceCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && iceCount > 0,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.zIndex(51f)
    ) {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(top = 12.dp, start = 14.dp)
                .clip(CircleShape)
                .background(Color(0xE67F1D1D))
                .border(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.72f), CircleShape)
                .clickable(onClick = onClick)
                .padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MedicalInformation,
                contentDescription = "Emergency ICE Info",
                tint = Color(0xFFFECACA),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "+ Emergency Info ($iceCount)",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            )
        }
    }
}

/**
 * Strict read-only full-screen modal exposing ONLY `isEmergencyIce == true` items while Safe-View
 * remains locked. Zero Share/Edit/Delete/Menu/Gallery access.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EmergencyIceLockedViewerDialog(
    iceItems: List<ScreenshotItem>,
    onDismiss: () -> Unit
) {
    if (iceItems.isEmpty()) return
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        val pagerState = rememberPagerState(pageCount = { iceItems.size })
        val activeIdx = pagerState.currentPage.coerceIn(0, iceItems.lastIndex)
        val activeItem = iceItems[activeIdx]

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val item = iceItems[page]
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.filename,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Read-Only ICE Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xD97F1D1D))
                        .border(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.65f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MedicalInformation,
                        contentDescription = null,
                        tint = Color(0xFFFECACA),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Emergency ICE • Read-Only (${activeIdx + 1}/${iceItems.size})",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xBF14151A))
                        .border(1.dp, Color(0x38FFFFFF), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Return to Lock Screen",
                        tint = Color.White
                    )
                }
            }

            // Bottom Card Caption & Safe-View Lock Notice
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xCC111216))
                    .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = activeItem.filename,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Gallery stays locked • Only ICE-tagged medical & family cards are visible",
                        color = Color(0xFFA1A1AA),
                        fontSize = 11.5.sp
                    )
                }
            }
        }
    }
}

/**
 * Tag / Untag any card as `Emergency ICE` directly inside Viewer `About / Info`.
 */
@Composable
fun EmergencyIceToggleRow(
    item: ScreenshotItem,
    onToggleIce: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(0xFFEF4444)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF18191E))
            .border(
                1.dp,
                if (item.isEmergencyIce) accent.copy(alpha = 0.55f) else Color(0x24FFFFFF),
                RoundedCornerShape(14.dp)
            )
            .clickable { onToggleIce(!item.isEmergencyIce) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.MedicalInformation,
            contentDescription = null,
            tint = if (item.isEmergencyIce) accent else Color(0xFFA1A1AA),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Emergency ICE Card",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (item.isEmergencyIce) {
                    "Visible read-only from Safe-View Lock Screen"
                } else {
                    "Make accessible from Safe-View Lock in emergencies"
                },
                color = if (item.isEmergencyIce) Color(0xFFFCA5A5) else Color(0xFFA1A1AA),
                fontSize = 11.5.sp
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        GlassToggle(
            checked = item.isEmergencyIce,
            onCheckedChange = onToggleIce
        )
    }
}

/**
 * Zero-Knowledge "Proof-of-Authenticity" Cryptographic Verification Card displayed in `About / Info`.
 */
@Composable
fun ProofOfAuthenticityCard(
    item: ScreenshotItem,
    onVerifyAuthenticity: suspend (ScreenshotItem, Boolean) -> AuthenticityVerificationReport,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var report by remember(item.id, item.authenticitySealStatus, item.authenticitySealedSha256) {
        mutableStateOf<AuthenticityVerificationReport?>(null)
    }
    var isVerifying by remember(item.id) { mutableStateOf(false) }

    LaunchedEffect(item.id, item.authenticitySealStatus, item.authenticitySealedSha256) {
        isVerifying = true
        report = runCatching { onVerifyAuthenticity(item, false) }.getOrNull()
        isVerifying = false
    }

    val verdict = report?.verdict ?: AuthenticityVerdict.fromDbStatus(item.authenticitySealStatus)
    val accent = when (verdict) {
        AuthenticityVerdict.VERIFIED_CAMERA_CAPTURE -> Color(0xFF22C55E)
        AuthenticityVerdict.EDITED_BY_GLIMPSE -> Color(0xFFF59E0B)
        AuthenticityVerdict.TAMPERED_OR_MODIFIED -> Color(0xFFEF4444)
        AuthenticityVerdict.UNVERIFIED_EXTERNAL -> Color(0xFF94A3B8)
    }
    val icon = when (verdict) {
        AuthenticityVerdict.VERIFIED_CAMERA_CAPTURE -> Icons.Rounded.Verified
        AuthenticityVerdict.TAMPERED_OR_MODIFIED -> Icons.Rounded.GppBad
        else -> Icons.Rounded.HelpOutline
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF18191E))
            .border(1.dp, accent.copy(alpha = 0.40f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isVerifying) "Checking Cryptographic Seal..." else verdict.badgeTitle,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            TextButton(
                onClick = {
                    if (!isVerifying) {
                        scope.launch {
                            isVerifying = true
                            val sealIfMissing = item.authenticitySealStatus.isNullOrBlank()
                            report = runCatching { onVerifyAuthenticity(item, sealIfMissing) }.getOrNull()
                            isVerifying = false
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (item.authenticitySealStatus.isNullOrBlank()) "Seal Now" else "Re-Verify",
                    color = accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = verdict.summary,
            color = Color(0xFFA1A1AA),
            fontSize = 11.5.sp
        )
        report?.shortFingerprint?.let { fp ->
            Text(
                text = "SHA-256 Digest: $fp${if (report?.hasHardwareKeystoreSignature == true) " • Hardware HMAC Sealed" else ""}",
                color = accent.copy(alpha = 0.9f),
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
