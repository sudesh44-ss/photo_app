package com.example.photo.ui.screens.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.viewer.DetectedSmartEntity
import com.example.photo.engine.viewer.SmartEntityType
import com.example.photo.engine.viewer.SmartGalleryActionKind
import com.example.photo.engine.viewer.SmartGalleryActionResolver
import com.example.photo.engine.viewer.SmartPhotoEntityExtractor
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay

/**
 * Zero-tap Smart Gallery Action Pill + 1-Tap Entity Copy Pills rendered above the single-photo
 * viewer's bottom dock. Surfaces the #1 highest-intent contextual action (`Call / Copy Number`,
 * `Track / Open Link`, `Clean & Copy Text`, `Cutout Sticker`) alongside extracted OTP/UPI/IFSC chips.
 */
@Composable
fun SmartEntityPillsBar(
    item: ScreenshotItem,
    isVisible: Boolean,
    onEntityCopied: (DetectedSmartEntity) -> Unit,
    isDocumentCandidate: Boolean = false,
    isCutoutEligible: Boolean = false,
    onCleanAndCopyText: (() -> Unit)? = null,
    onCutoutSticker: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val colors = LocalAppColors.current

    var entities by remember(item.id, item.dateModified, item.ocrText) {
        mutableStateOf(SmartPhotoEntityExtractor.peekCached(item) ?: emptyList())
    }
    var copiedEntityKey by remember(item.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(item.id, item.dateModified, item.ocrText) {
        entities = SmartPhotoEntityExtractor.extractForItem(context, item)
    }

    LaunchedEffect(copiedEntityKey) {
        if (copiedEntityKey != null) {
            delay(1500L)
            copiedEntityKey = null
        }
    }

    val primaryAction = remember(item.id, entities, isDocumentCandidate, isCutoutEligible) {
        SmartGalleryActionResolver.resolvePrimaryAction(
            item = item,
            entities = entities,
            isDocumentCandidate = isDocumentCandidate,
            isCutoutEligible = isCutoutEligible
        )
    }

    AnimatedVisibility(
        visible = isVisible && (primaryAction != null || entities.isNotEmpty()),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        val pillBg = if (colors.isDark) Color(0xE0101218) else Color(0xF0F7F8FC)
        val borderColor = if (colors.isDark) Color(0x38FFFFFF) else Color(0x22000000)
        val textColor = if (colors.isDark) Color.White else Color(0xFF111827)

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (primaryAction != null) {
                item(key = "smart_hero:${primaryAction.kind.name}") {
                    val heroAccent = when (primaryAction.kind) {
                        SmartGalleryActionKind.CALL_OR_COPY_PHONE -> if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                        SmartGalleryActionKind.EMAIL_CONTACT -> if (colors.isDark) Color(0xFF93C5FD) else Color(0xFF2563EB)
                        SmartGalleryActionKind.TRACK_OR_OPEN_LINK -> if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                        SmartGalleryActionKind.CLEAN_AND_COPY_TEXT -> if (colors.isDark) Color(0xFF6EE7B7) else Color(0xFF059669)
                        SmartGalleryActionKind.CUTOUT_STICKER -> if (colors.isDark) Color(0xFFF472B6) else Color(0xFFDB2777)
                    }
                    val heroIcon = when (primaryAction.kind) {
                        SmartGalleryActionKind.CALL_OR_COPY_PHONE -> Icons.Rounded.Call
                        SmartGalleryActionKind.EMAIL_CONTACT -> Icons.Rounded.Email
                        SmartGalleryActionKind.TRACK_OR_OPEN_LINK -> Icons.Rounded.OpenInNew
                        SmartGalleryActionKind.CLEAN_AND_COPY_TEXT -> Icons.Rounded.DocumentScanner
                        SmartGalleryActionKind.CUTOUT_STICKER -> Icons.Rounded.AutoFixHigh
                    }

                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(1.2.dp, heroAccent.copy(alpha = 0.68f), CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                when (primaryAction.kind) {
                                    SmartGalleryActionKind.CALL_OR_COPY_PHONE -> {
                                        val phone = primaryAction.payload.orEmpty()
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                                        }
                                    }
                                    SmartGalleryActionKind.EMAIL_CONTACT -> {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Copied Email", primaryAction.payload.orEmpty()))
                                        primaryAction.matchedEntity?.let(onEntityCopied)
                                    }
                                    SmartGalleryActionKind.TRACK_OR_OPEN_LINK -> {
                                        val target = primaryAction.payload.orEmpty()
                                        if (target.startsWith("http", ignoreCase = true)) {
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                                        } else {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Copied ID", target))
                                            primaryAction.matchedEntity?.let(onEntityCopied)
                                        }
                                    }
                                    SmartGalleryActionKind.CLEAN_AND_COPY_TEXT -> {
                                        val ocr = primaryAction.payload
                                        if (!ocr.isNullOrBlank()) {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Document Text", ocr))
                                        }
                                        onCleanAndCopyText?.invoke()
                                    }
                                    SmartGalleryActionKind.CUTOUT_STICKER -> {
                                        onCutoutSticker?.invoke()
                                    }
                                }
                            }
                            .padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = heroIcon,
                            contentDescription = null,
                            tint = heroAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = primaryAction.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = textColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }

            items(
                items = entities,
                key = { "${it.type.name}:${it.rawValue}" }
            ) { entity ->
                val key = "${entity.type.name}:${entity.rawValue}"
                val isCopied = copiedEntityKey == key
                val accent = when {
                    isCopied -> if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                    else -> entityAccentColor(entity.type, colors.isDark)
                }
                val icon = when {
                    isCopied -> Icons.Rounded.Check
                    else -> entityIcon(entity.type)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(
                                width = 1.dp,
                                color = if (isCopied) accent.copy(alpha = 0.75f) else borderColor,
                                shape = CircleShape
                            )
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Copied Value", entity.rawValue))
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                copiedEntityKey = key
                                onEntityCopied(entity)
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isCopied) "Copied" else entity.pillLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (isCopied) accent else textColor,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        )
                    }

                    if (entity.type == SmartEntityType.PHONE) {
                        val callTint = if (colors.isDark) Color(0xFF6EE7B7) else Color(0xFF059669)
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(pillBg)
                                .border(1.dp, callTint.copy(alpha = 0.45f), CircleShape)
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:${entity.rawValue}"))
                                        )
                                    }
                                }
                                .padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Call",
                                tint = callTint,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Call",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = textColor,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

internal enum class SmartChipActionType {
    CALL,
    COPY,
    COPY_PHONE,
    COPY_TEXT,
    COPY_LINK,
    COPY_OTP,
    COPY_UPI,
    COPY_IFSC,
    COPY_ID,
    COPY_EMAIL
}

internal fun resolveSmartChipActionType(
    entityType: SmartEntityType,
    isCallChip: Boolean = false
): SmartChipActionType = when {
    isCallChip -> SmartChipActionType.CALL
    entityType == SmartEntityType.PHONE -> SmartChipActionType.COPY_PHONE
    entityType == SmartEntityType.URL -> SmartChipActionType.COPY_LINK
    entityType == SmartEntityType.OTP -> SmartChipActionType.COPY_OTP
    entityType == SmartEntityType.UPI -> SmartChipActionType.COPY_UPI
    entityType == SmartEntityType.BANK_IFSC -> SmartChipActionType.COPY_IFSC
    entityType == SmartEntityType.REFERENCE_ID -> SmartChipActionType.COPY_ID
    entityType == SmartEntityType.EMAIL -> SmartChipActionType.COPY_EMAIL
    else -> SmartChipActionType.COPY
}

internal fun iconForSmartChipAction(actionType: SmartChipActionType) = when (actionType) {
    SmartChipActionType.CALL -> Icons.Rounded.Call
    SmartChipActionType.COPY,
    SmartChipActionType.COPY_PHONE,
    SmartChipActionType.COPY_TEXT -> Icons.Rounded.ContentCopy
    SmartChipActionType.COPY_LINK -> Icons.Rounded.Link
    SmartChipActionType.COPY_OTP -> Icons.Rounded.Pin
    SmartChipActionType.COPY_UPI -> Icons.Rounded.AccountBalanceWallet
    SmartChipActionType.COPY_IFSC -> Icons.Rounded.AccountBalance
    SmartChipActionType.COPY_ID -> Icons.Rounded.ConfirmationNumber
    SmartChipActionType.COPY_EMAIL -> Icons.Rounded.Email
}

private fun entityIcon(type: SmartEntityType) =
    iconForSmartChipAction(resolveSmartChipActionType(entityType = type, isCallChip = false))

private fun entityAccentColor(type: SmartEntityType, isDark: Boolean): Color = when (type) {
    SmartEntityType.OTP -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    SmartEntityType.PHONE -> if (isDark) Color(0xFF6EE7B7) else Color(0xFF059669)
    SmartEntityType.UPI -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    SmartEntityType.BANK_IFSC -> if (isDark) Color(0xFFC4B5FD) else Color(0xFF6D28D9)
    SmartEntityType.REFERENCE_ID -> if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)
    SmartEntityType.EMAIL -> if (isDark) Color(0xFF93C5FD) else Color(0xFF2563EB)
    SmartEntityType.URL -> if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1)
}
