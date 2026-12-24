package com.example.photo.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.share.MomentShareMode
import com.example.photo.engine.share.MomentShareProgress
import com.example.photo.engine.share.MomentShareProtocol
import com.example.photo.engine.share.MomentShareServer
import com.example.photo.engine.share.MomentShareSessionManager
import com.example.photo.engine.share.MomentShareStatus
import com.example.photo.engine.share.SharedMomentItem
import com.example.photo.engine.share.SignalingEventType
import com.example.photo.engine.share.WebRtcMomentTransport
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.QrCodeEncoder

/**
 * Reusable **Glimpse Share / QR Dialog** (`Nearby (Offline)` | `Online (Any Distance)`)
 * with 5-minute countdown timer, copyable App Link, plain-language mode confirmation popup,
 * and live P2P transfer progress states.
 */
@Composable
fun MomentQrShareDialog(
    title: String,
    shareItems: List<SharedMomentItem>,
    fallbackShareUrl: String = "",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val clipboardManager = LocalClipboardManager.current
    val sharePrefs = remember(context) {
        context.getSharedPreferences("glimpse_moment_share_prefs", Context.MODE_PRIVATE)
    }
    var shareMode by remember(title, shareItems.size) {
        mutableStateOf(MomentShareMode.NEARBY_OFFLINE)
    }
    var pendingModeInfoPopup by remember(title) {
        mutableStateOf<MomentShareMode?>(null)
    }
    var sessionEpoch by remember(title, shareItems.size) { mutableStateOf(0) }

    val shareServer = remember(title, shareItems) {
        MomentShareServer(
            context = context,
            momentTitle = title,
            items = shareItems
        )
    }
    val sessionManager = remember(title, sessionEpoch, shareMode) {
        MomentShareSessionManager(
            expirySeconds = MomentShareProtocol.DEFAULT_EXPIRY_SECONDS,
            onExpired = {
                shareServer.stop()
                MomentShareProtocol.updateProgress(
                    MomentShareProgress(
                        status = MomentShareStatus.EXPIRED,
                        momentTitle = title,
                        totalCount = shareItems.size,
                        isSender = true,
                        secondsRemaining = 0
                    )
                )
            }
        )
    }
    val secondsRemaining by sessionManager.secondsRemaining.collectAsState()
    val sessionShareUrl by sessionManager.shareUrl.collectAsState()
    val sessionStatus by sessionManager.status.collectAsState()
    var p2pQrUrl by remember(title, sessionEpoch, shareMode) { mutableStateOf(fallbackShareUrl) }
    val transferProgress by MomentShareProtocol.activeProgress.collectAsState()

    DisposableEffect(shareServer, sessionManager, shareMode) {
        val (sessionId, token) = sessionManager.startNewSession()
        val payload = shareServer.start()
        val signaling = if (shareMode == MomentShareMode.ONLINE_ANY_DISTANCE) {
            WebRtcMomentTransport(
                context = context,
                sessionId = sessionId,
                sessionToken = token,
                onMessage = { msg ->
                    if (msg.event == SignalingEventType.PEER_JOIN) {
                        sessionManager.onPeerJoined()
                    }
                }
            ).also { if (it.isConfigured()) it.connect() }
        } else {
            null
        }
        p2pQrUrl = when (shareMode) {
            MomentShareMode.NEARBY_OFFLINE -> {
                payload?.toUriString()
                    ?: MomentShareProtocol.buildNearbyUri(sessionId, token)
            }
            MomentShareMode.ONLINE_ANY_DISTANCE -> {
                sessionManager.shareUrl.value.ifBlank {
                    MomentShareProtocol.buildAppLinkUrl(sessionId, token)
                }
            }
        }
        onDispose {
            signaling?.disconnect()
            sessionManager.close()
            shareServer.stop()
            MomentShareProtocol.resetProgress()
        }
    }

    val isOnlineMode = shareMode == MomentShareMode.ONLINE_ANY_DISTANCE
    val effectiveShareUrl = if (isOnlineMode) {
        sessionShareUrl.ifBlank { p2pQrUrl }
    } else {
        p2pQrUrl
    }
    val qrBitmap = remember(effectiveShareUrl) {
        QrCodeEncoder.encodeToBitmap(
            effectiveShareUrl.ifBlank { "https://glimpse.sudeshcreation.shop" },
            pixelSize = 512
        )
    }
    val isExpired = sessionStatus == MomentShareStatus.EXPIRED ||
        transferProgress.status == MomentShareStatus.EXPIRED

    GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (colors.isDark) Color(0xFF141418) else Color.White,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = title.ifBlank { "Scan to view Moment" },
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val nearbySelected = !isOnlineMode
                    Surface(
                        shape = CircleShape,
                        color = if (nearbySelected) colors.primaryButtonFill else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (shareMode != MomentShareMode.NEARBY_OFFLINE) {
                                    MomentShareProtocol.resetProgress()
                                    shareMode = MomentShareMode.NEARBY_OFFLINE
                                    sessionEpoch++
                                    if (!sharePrefs.getBoolean("hide_mode_info_nearby", false)) {
                                        pendingModeInfoPopup = MomentShareMode.NEARBY_OFFLINE
                                    }
                                }
                            }
                    ) {
                        Text(
                            text = "Nearby (Offline)",
                            color = if (nearbySelected) colors.primaryButtonContent else colors.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (isOnlineMode) colors.primaryButtonFill else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                if (shareMode != MomentShareMode.ONLINE_ANY_DISTANCE) {
                                    MomentShareProtocol.resetProgress()
                                    shareMode = MomentShareMode.ONLINE_ANY_DISTANCE
                                    sessionEpoch++
                                    if (!sharePrefs.getBoolean("hide_mode_info_online", false)) {
                                        pendingModeInfoPopup = MomentShareMode.ONLINE_ANY_DISTANCE
                                    }
                                }
                            }
                    ) {
                        Text(
                            text = "Online (Any Distance)",
                            color = if (isOnlineMode) colors.primaryButtonContent else colors.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                        )
                    }
                }

                when {
                    isExpired -> {
                        Text(
                            text = "QR Expired",
                            color = Color(0xFFF59E0B),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isOnlineMode) {
                                "No one scanned or opened the link within 5 minutes."
                            } else {
                                "No nearby phone scanned the QR within 5 minutes."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                MomentShareProtocol.resetProgress()
                                sessionEpoch++
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonFill,
                                contentColor = colors.primaryButtonContent
                            )
                        ) {
                            Text("Generate New QR", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    transferProgress.status == MomentShareStatus.REJECTED -> {
                        Text(
                            text = "Sharing rejected",
                            color = Color(0xFFF87171),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "The receiver declined the transfer. Temporary session closed.",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                        )
                    }
                    transferProgress.status == MomentShareStatus.TRANSFERRING -> {
                        Text(
                            text = "Sending ${transferProgress.currentIndex} / ${transferProgress.totalCount} • ${transferProgress.percent}%",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { (transferProgress.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                        )
                    }
                    transferProgress.status == MomentShareStatus.COMPLETED -> {
                        Text(
                            text = "Shared successfully!",
                            color = Color(0xFF22C55E),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Temporary session closed automatically.",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                        )
                    }
                    else -> {
                        val connected = sessionStatus == MomentShareStatus.PEER_CONNECTED
                        Surface(
                            shape = CircleShape,
                            color = if (connected) Color(0x2622C55E) else Color(0x26F59E0B),
                            border = BorderStroke(1.dp, if (connected) Color(0x6622C55E) else Color(0x66F59E0B))
                        ) {
                            val badgeText = if (connected) {
                                "Peer connected • Timer locked"
                            } else {
                                "Valid for ${MomentShareSessionManager.formatCountdown(secondsRemaining)}"
                            }
                            Text(
                                text = badgeText,
                                color = if (connected) Color(0xFF22C55E) else Color(0xFFFBBF24),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Album Share QR Code",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Text(
                            text = if (isOnlineMode) {
                                "Waiting for scan or link open..."
                            } else {
                                "No internet needed • Keep both phones nearby"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isOnlineMode) {
                            val displayLink = effectiveShareUrl
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.cardFill)
                                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = displayLink,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(displayLink))
                                        Toast.makeText(context, "Share link copied", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Copy Link",
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
    )

    pendingModeInfoPopup?.let { infoMode ->
        val isOfflineInfo = infoMode == MomentShareMode.NEARBY_OFFLINE
        var dontShowAgain by remember(infoMode) { mutableStateOf(false) }
        val badgeText = if (isOfflineInfo) "No Internet Used" else "Uses Internet"
        val badgeColor = if (isOfflineInfo) Color(0xFF22C55E) else Color(0xFF3B82F6)
        val infoTitle = if (isOfflineInfo) "Fast Offline Share" else "Online Share"
        val infoBody = if (isOfflineInfo) {
            "Files will share quickly without using internet. Keep both phones nearby."
        } else {
            "This will use your mobile data or Wi-Fi to share files."
        }

        GlimpseAlertDialog(
            onDismissRequest = { pendingModeInfoPopup = null },
            containerColor = if (colors.isDark) Color(0xFF141418) else Color.White,
            shape = RoundedCornerShape(22.dp),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = badgeColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = infoTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = infoBody,
                        style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { dontShowAgain = !dontShowAgain }
                    ) {
                        Checkbox(
                            checked = dontShowAgain,
                            onCheckedChange = { dontShowAgain = it }
                        )
                        Text(
                            text = "Don't show again",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (dontShowAgain) {
                            val prefKey = if (isOfflineInfo) "hide_mode_info_nearby" else "hide_mode_info_online"
                            sharePrefs.edit().putBoolean(prefKey, true).apply()
                        }
                        pendingModeInfoPopup = null
                    }
                ) {
                    Text("Got it", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}
