package com.example.photo.ui.components

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.security.BiometricUnlockHelper
import com.example.photo.engine.security.VaultAuthMode
import com.example.photo.engine.security.VaultCredentialValidation
import com.example.photo.engine.security.VaultPromptKind
import com.example.photo.engine.security.findFragmentActivity
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import kotlin.math.hypot

/**
 * Interactive 3x3 Android-style dot Pattern Lock Canvas with live connector path,
 * collinear midpoint auto-inclusion, and per-node haptic tick feedback.
 */
@Composable
fun VaultPatternGridCanvas(
    isError: Boolean = false,
    enabled: Boolean = true,
    onPatternCompleted: (List<Int>) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current
    val selectedNodes = remember { mutableStateListOf<Int>() }
    var currentTouchPos by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(isError) {
        if (isError) {
            kotlinx.coroutines.delay(550L)
            selectedNodes.clear()
            currentTouchPos = null
        }
    }

    val strokeColor by animateColorAsState(
        targetValue = when {
            isError -> Color(0xFFF87171)
            colors.isDark -> Color(0xFF38BDF8)
            else -> Color(0xFF2563EB)
        },
        label = "patternStroke"
    )
    val dotIdleColor = if (colors.isDark) Color.White.copy(alpha = 0.28f) else Color(0xFF94A3B8)

    fun midpointBetween(a: Int, b: Int): Int? {
        val ax = a % 3
        val ay = a / 3
        val bx = b % 3
        val by = b / 3
        val dx = kotlin.math.abs(ax - bx)
        val dy = kotlin.math.abs(ay - by)
        return if ((dx == 2 && dy == 0) || (dx == 0 && dy == 2) || (dx == 2 && dy == 2)) {
            ((ay + by) / 2) * 3 + ((ax + bx) / 2)
        } else null
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(if (colors.isDark) Color.White.copy(alpha = 0.04f) else Color(0xFFF1F5F9))
            .border(
                1.dp,
                if (isError) Color(0xFFF87171).copy(alpha = 0.7f) else colors.border,
                RoundedCornerShape(20.dp)
            )
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                fun hitTest(pos: Offset): Int? {
                    val cellW = size.width / 3f
                    val cellH = size.height / 3f
                    val radius = minOf(cellW, cellH) * 0.34f
                    for (idx in 0 until 9) {
                        val cx = (idx % 3 + 0.5f) * cellW
                        val cy = (idx / 3 + 0.5f) * cellH
                        if (hypot(pos.x - cx, pos.y - cy) <= radius) {
                            return idx
                        }
                    }
                    return null
                }

                fun addNodeIfNew(idx: Int) {
                    if (idx in selectedNodes) return
                    val last = selectedNodes.lastOrNull()
                    if (last != null) {
                        val mid = midpointBetween(last, idx)
                        if (mid != null && mid !in selectedNodes) {
                            selectedNodes.add(mid)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                    selectedNodes.add(idx)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }

                detectDragGestures(
                    onDragStart = { startOffset ->
                        selectedNodes.clear()
                        currentTouchPos = startOffset
                        hitTest(startOffset)?.let { addNodeIfNew(it) }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        currentTouchPos = change.position
                        hitTest(change.position)?.let { addNodeIfNew(it) }
                    },
                    onDragEnd = {
                        currentTouchPos = null
                        val captured = selectedNodes.toList()
                        if (captured.isNotEmpty()) {
                            onPatternCompleted(captured)
                        }
                    },
                    onDragCancel = {
                        selectedNodes.clear()
                        currentTouchPos = null
                    }
                )
            }
    ) {
        val cellW = size.width / 3f
        val cellH = size.height / 3f
        fun centerOf(idx: Int): Offset = Offset(
            x = (idx % 3 + 0.5f) * cellW,
            y = (idx / 3 + 0.5f) * cellH
        )

        if (selectedNodes.isNotEmpty()) {
            val linePath = Path().apply {
                val first = centerOf(selectedNodes.first())
                moveTo(first.x, first.y)
                for (i in 1 until selectedNodes.size) {
                    val p = centerOf(selectedNodes[i])
                    lineTo(p.x, p.y)
                }
                currentTouchPos?.let { touch ->
                    lineTo(touch.x, touch.y)
                }
            }
            drawPath(
                path = linePath,
                color = strokeColor.copy(alpha = 0.25f),
                style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = linePath,
                color = strokeColor,
                style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        for (idx in 0 until 9) {
            val center = centerOf(idx)
            val isHit = idx in selectedNodes
            if (isHit) {
                drawCircle(
                    color = strokeColor.copy(alpha = 0.22f),
                    radius = 28f,
                    center = center
                )
                drawCircle(
                    color = strokeColor,
                    radius = 12f,
                    center = center
                )
            } else {
                drawCircle(
                    color = dotIdleColor,
                    radius = 9f,
                    center = center
                )
            }
        }
    }
}

/**
 * Sleek 4/6-digit Numeric Keypad with masked dot indicators.
 */
@Composable
fun VaultNumericPinPad(
    pinValue: String,
    targetLength: Int,
    onPinChange: (String) -> Unit,
    onComplete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current
    val accent = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF2563EB)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Masked dot indicator row
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(targetLength) { index ->
                val filled = index < pinValue.length
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(if (filled) accent else Color.Transparent)
                        .border(
                            width = 1.5.dp,
                            color = if (filled) accent else colors.border,
                            shape = CircleShape
                        )
                )
            }
        }

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("CLR", "0", "DEL")
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    row.forEach { key ->
                        Surface(
                            shape = CircleShape,
                            color = if (colors.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .size(62.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    when (key) {
                                        "CLR" -> onPinChange("")
                                        "DEL" -> if (pinValue.isNotEmpty()) onPinChange(pinValue.dropLast(1))
                                        else -> {
                                            if (pinValue.length < targetLength) {
                                                val updated = pinValue + key
                                                onPinChange(updated)
                                                if (updated.length == targetLength) {
                                                    onComplete(updated)
                                                }
                                            }
                                        }
                                    }
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                when (key) {
                                    "DEL" -> Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = "Backspace",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    "CLR" -> Text(
                                        text = "C",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            color = colors.textSecondary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    else -> Text(
                                        text = key,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 21.sp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Alphanumeric + Special Character Strong Password input with live strength indicator.
 */
@Composable
fun VaultStrongPasswordInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isVisible: Boolean,
    onToggleVisibility: () -> Unit,
    showStrengthMeter: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {}
) {
    val colors = LocalAppColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = label,
                    color = if (!colors.isDark) Color(0xFF9CA3AF) else colors.textMuted,
                    fontSize = 13.sp
                )
            },
            singleLine = true,
            visualTransformation = if (isVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = imeAction
            ),
            keyboardActions = KeyboardActions(
                onDone = { onImeAction() },
                onNext = { onImeAction() }
            ),
            trailingIcon = {
                IconButton(onClick = onToggleVisibility) {
                    Icon(
                        imageVector = if (isVisible) AppIcons.Visibility else AppIcons.VisibilityOff,
                        contentDescription = if (isVisible) "Hide password" else "Show password",
                        tint = if (!colors.isDark) Color(0xFF6B7280) else colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            },
            shape = RoundedCornerShape(AppRadii.card),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                unfocusedBorderColor = colors.border,
                focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )
        if (showStrengthMeter && value.isNotEmpty()) {
            val (strengthLabel, strengthFrac) = VaultCredentialValidation.passwordStrength(value)
            val barColor = when (strengthLabel) {
                "Weak" -> Color(0xFFEF4444)
                "Fair" -> Color(0xFFF59E0B)
                "Strong" -> Color(0xFF38BDF8)
                else -> Color(0xFF22C55E)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinearProgressIndicator(
                    progress = { strengthFrac },
                    color = barColor,
                    trackColor = colors.surfaceElevated,
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                )
                Text(
                    text = strengthLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = barColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                )
            }
        }
    }
}

/**
 * Frosted Liquid Glass Multi-Mode Vault & App Lock configuration sheet supporting all 6 methods:
 * 1. System Screen Lock (Device Credential)
 * 2. Pattern Lock (3x3 Dot Grid)
 * 3. Number PIN (4 or 6 digits)
 * 4. Alphanumeric + Special Character Password
 * 5. Biometric (Fingerprint)
 * 6. Face Scan (Face Unlock)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultMultiModeConfigSheet(
    primaryAuthMode: VaultAuthMode,
    pinLengthPreference: Int,
    fingerprintEnabled: Boolean,
    faceScanEnabled: Boolean,
    useSamePassword: Boolean,
    hasDecoyPassword: Boolean,
    onSelectScreenLock: () -> Unit,
    onOpenSetupMode: (VaultAuthMode) -> Unit,
    onVerifyCurrentBeforeDisable: () -> Unit,
    onToggleFingerprint: (Boolean) -> Unit,
    onToggleFaceScan: (Boolean) -> Unit,
    onToggleUseSamePassword: (Boolean) -> Unit,
    onOpenDecoyAction: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val isDeviceSecure = remember(context) { BiometricUnlockHelper.isDeviceSecure(context) }
    val isFingerprintReady = remember(context) { BiometricUnlockHelper.isFingerprintAvailable(context) }
    val isFaceReady = remember(context) { BiometricUnlockHelper.isFaceScanAvailable(context) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val screenLockTestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            onSelectScreenLock()
            statusMessage = "System Screen Lock activated"
        }
    }

    val sheetBg = if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF161618)
    val sheetScrim = if (!colors.isDark) Color.Black.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.72f)
    val sheetTopRim = if (!colors.isDark) Color(0x14000000) else Color.White.copy(alpha = 0.12f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = sheetBg,
        scrimColor = sheetScrim,
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(sheetTopRim)
                )
                BottomSheetDefaults.DragHandle(
                    color = if (!colors.isDark) Color(0x26000000) else colors.border
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    GlassIconRing(
                        icon = AppIcons.Lock,
                        size = 38.dp,
                        iconSize = 18.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Vault & App Lock",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 19.sp,
                                color = colors.textPrimary
                            )
                        )
                        Text(
                            text = "Choose any of 6 unlock methods",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(AppIcons.Close, contentDescription = "Close", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                }
            }

            statusMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF38BDF8).copy(alpha = 0.14f))
                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(msg, fontSize = 12.sp, color = colors.textPrimary)
                }
            }

            Text(
                text = "PRIMARY LOCK TYPE",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = colors.textMuted,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                )
            )

            // 1. System Screen Lock (Device Credential)
            AuthModeOptionCard(
                title = "1. System Screen Lock",
                subtitle = if (isDeviceSecure) "Phone PIN, Pattern, or Password" else "Set a phone Screen Lock in Android Settings first",
                icon = Icons.Outlined.PhonelinkLock,
                isActive = primaryAuthMode == VaultAuthMode.SCREEN_LOCK,
                actionLabel = if (primaryAuthMode == VaultAuthMode.SCREEN_LOCK) "Active" else "Enable",
                onClick = {
                    if (!isDeviceSecure) {
                        statusMessage = "Please enable a PIN/Pattern/Password in Android Settings first."
                    } else {
                        BiometricUnlockHelper.requestVaultAuthentication(
                            context = context,
                            activity = activity,
                            kind = VaultPromptKind.SCREEN_LOCK,
                            title = "Enable System Screen Lock",
                            subtitle = "Verify device credential to lock Glimpse Vault",
                            onLaunchKeyguardCredentialIntent = { screenLockTestLauncher.launch(it) },
                            onSuccess = {
                                onSelectScreenLock()
                                statusMessage = "System Screen Lock activated"
                            },
                            onFailure = { err -> statusMessage = err }
                        )
                    }
                }
            )

            // 2. Pattern Lock (3x3 Dot Grid)
            AuthModeOptionCard(
                title = "2. Pattern Lock (3×3 Grid)",
                subtitle = "Connect 4 or more dots on custom canvas",
                icon = Icons.Outlined.GridOn,
                isActive = primaryAuthMode == VaultAuthMode.PATTERN,
                actionLabel = if (primaryAuthMode == VaultAuthMode.PATTERN) "Change" else "Set Pattern",
                onClick = { onOpenSetupMode(VaultAuthMode.PATTERN) }
            )

            // 3. Number PIN (4 or 6 Digits)
            AuthModeOptionCard(
                title = "3. Number PIN (4 or 6 Digits)",
                subtitle = if (primaryAuthMode == VaultAuthMode.PIN) "$pinLengthPreference-digit numeric PIN active" else "Fast numeric keypad",
                icon = Icons.Outlined.Pin,
                isActive = primaryAuthMode == VaultAuthMode.PIN,
                actionLabel = if (primaryAuthMode == VaultAuthMode.PIN) "Change" else "Set PIN",
                onClick = { onOpenSetupMode(VaultAuthMode.PIN) }
            )

            // 4. Alphanumeric + Special Character Password
            AuthModeOptionCard(
                title = "4. Strong Password",
                subtitle = "Alphabets, numbers & special characters (@#\$! etc.)",
                icon = Icons.Outlined.Password,
                isActive = primaryAuthMode == VaultAuthMode.PASSWORD,
                actionLabel = if (primaryAuthMode == VaultAuthMode.PASSWORD) "Change" else "Set Password",
                onClick = { onOpenSetupMode(VaultAuthMode.PASSWORD) }
            )

            HorizontalDivider(color = colors.border)

            Text(
                text = "BIOMETRIC & FACE UNLOCK",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = colors.textMuted,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                )
            )

            // 5. Biometric (Fingerprint)
            AuthModeToggleCard(
                title = "5. Biometric (Fingerprint)",
                subtitle = if (isFingerprintReady) "One-touch Fingerprint via BiometricPrompt" else "Enroll a Fingerprint in Android Settings to use",
                icon = Icons.Outlined.Fingerprint,
                checked = fingerprintEnabled,
                onCheckedChange = { wantEnable ->
                    if (!wantEnable) {
                        onToggleFingerprint(false)
                        statusMessage = "Fingerprint unlock disabled"
                    } else if (!isFingerprintReady) {
                        statusMessage = "No Fingerprint enrolled on this device"
                    } else {
                        BiometricUnlockHelper.requestVaultAuthentication(
                            context = context,
                            activity = activity,
                            kind = VaultPromptKind.FINGERPRINT,
                            title = "Enable Fingerprint Unlock",
                            subtitle = "Touch the fingerprint sensor to confirm",
                            fallbackButtonText = "Cancel",
                            onLaunchKeyguardCredentialIntent = { screenLockTestLauncher.launch(it) },
                            onFallbackRequested = {},
                            onSuccess = {
                                onToggleFingerprint(true)
                                statusMessage = "Fingerprint unlock enabled"
                            },
                            onFailure = { err -> statusMessage = err }
                        )
                    }
                }
            )

            // 6. Face Scan (Face Unlock)
            AuthModeToggleCard(
                title = "6. Face Scan (Face Unlock)",
                subtitle = if (isFaceReady || isDeviceSecure) {
                    "Android Face Unlock with graceful credential fallback"
                } else {
                    "Set up Face Unlock or Screen Lock in Android Settings"
                },
                icon = Icons.Outlined.Face,
                checked = faceScanEnabled,
                onCheckedChange = { wantEnable ->
                    if (!wantEnable) {
                        onToggleFaceScan(false)
                        statusMessage = "Face Scan unlock disabled"
                    } else {
                        BiometricUnlockHelper.requestVaultAuthentication(
                            context = context,
                            activity = activity,
                            kind = VaultPromptKind.FACE_SCAN,
                            title = "Enable Face Scan Unlock",
                            subtitle = "Look at the front camera to confirm Face Unlock",
                            fallbackButtonText = "Cancel",
                            onLaunchKeyguardCredentialIntent = { screenLockTestLauncher.launch(it) },
                            onFallbackRequested = {},
                            onSuccess = {
                                onToggleFaceScan(true)
                                statusMessage = "Face Scan unlock enabled"
                            },
                            onFailure = { err -> statusMessage = err }
                        )
                    }
                }
            )

            HorizontalDivider(color = colors.border)

            // Decoy & Same-Lock Extras + Disable
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Decoy Stealth PIN",
                        style = MaterialTheme.typography.titleSmall.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = if (hasDecoyPassword) "Active — opens 0-item decoy vault" else "Optional alternate PIN under duress",
                        style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary, fontSize = 11.5.sp)
                    )
                }
                TextButton(onClick = onOpenDecoyAction) {
                    Text(if (hasDecoyPassword) "Manage" else "Set Decoy")
                }
            }

            if (primaryAuthMode != VaultAuthMode.NONE || fingerprintEnabled || faceScanEnabled) {
                OutlinedButton(
                    onClick = onVerifyCurrentBeforeDisable,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF87171)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Disable Vault Lock", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun AuthModeOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isActive: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val accent = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF2563EB)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isActive) accent.copy(alpha = 0.11f) else colors.cardFill)
            .border(1.dp, if (isActive) accent.copy(alpha = 0.55f) else colors.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassIconRing(icon = icon, size = 38.dp, iconSize = 18.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colors.textSecondary,
                    fontSize = 11.5.sp
                )
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isActive) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (isActive) accent else colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}

@Composable
private fun AuthModeToggleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val accent = Color(0xFF10B981)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (checked) accent.copy(alpha = 0.10f) else colors.cardFill)
            .border(1.dp, if (checked) accent.copy(alpha = 0.48f) else colors.border, shape)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassIconRing(icon = icon, size = 38.dp, iconSize = 18.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colors.textSecondary,
                    fontSize = 11.5.sp
                )
            )
        }
        GlassToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Interactive Setup & Confirm Dialog for Pattern Lock, 4/6-digit Number PIN, and Strong Password.
 */
@Composable
fun VaultCredentialSetupDialog(
    mode: VaultAuthMode,
    initialPinLength: Int = 4,
    requiresCurrentVerification: Boolean = false,
    onVerifyCurrent: (String) -> Boolean = { true },
    onSaveCredential: (secret: String, mode: VaultAuthMode) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    var step by remember { mutableIntStateOf(if (requiresCurrentVerification) 0 else 1) } // 0=verify old, 1=enter new, 2=confirm new
    var pinLen by remember { mutableIntStateOf(if (initialPinLength == 6) 6 else 4) }

    var currentAttempt by remember { mutableStateOf("") }
    var firstSecret by remember { mutableStateOf("") }
    var pinDraft by remember { mutableStateOf("") }
    var pwDraft by remember { mutableStateOf("") }
    var pwVisible by remember { mutableStateOf(false) }
    var patternError by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val title = when (step) {
        0 -> "Verify Current Lock"
        1 -> when (mode) {
            VaultAuthMode.PATTERN -> "Draw New Pattern"
            VaultAuthMode.PIN -> "Create ${pinLen}-Digit PIN"
            else -> "Create Strong Password"
        }
        else -> when (mode) {
            VaultAuthMode.PATTERN -> "Confirm Pattern"
            VaultAuthMode.PIN -> "Confirm ${pinLen}-Digit PIN"
            else -> "Confirm Password"
        }
    }

    GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when {
                    step == 0 -> {
                        Text(
                            text = "Confirm your existing vault passcode/pattern to continue.",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                        )
                        VaultStrongPasswordInput(
                            value = currentAttempt,
                            onValueChange = { currentAttempt = it; errorMsg = null },
                            label = "Current Passcode",
                            isVisible = pwVisible,
                            onToggleVisibility = { pwVisible = !pwVisible }
                        )
                    }
                    mode == VaultAuthMode.PATTERN -> {
                        Text(
                            text = if (step == 1) "Connect at least 4 dots on the 3×3 grid" else "Draw the same pattern again to confirm",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                            textAlign = TextAlign.Center
                        )
                        VaultPatternGridCanvas(
                            isError = patternError,
                            onPatternCompleted = { nodes ->
                                val validationErr = VaultCredentialValidation.validatePattern(nodes)
                                if (validationErr != null) {
                                    patternError = true
                                    errorMsg = validationErr
                                    return@VaultPatternGridCanvas
                                }
                                val encoded = VaultCredentialValidation.encodePattern(nodes)
                                patternError = false
                                errorMsg = null
                                if (step == 1) {
                                    firstSecret = encoded
                                    step = 2
                                } else {
                                    if (encoded == firstSecret) {
                                        onSaveCredential(encoded, VaultAuthMode.PATTERN)
                                        onDismiss()
                                    } else {
                                        patternError = true
                                        errorMsg = "Patterns do not match. Draw again."
                                    }
                                }
                            },
                            modifier = Modifier.size(230.dp)
                        )
                    }
                    mode == VaultAuthMode.PIN -> {
                        if (step == 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(4, 6).forEach { len ->
                                    val sel = pinLen == len
                                    Surface(
                                        shape = CircleShape,
                                        color = if (sel) colors.primaryButtonFill else colors.cardFill,
                                        border = BorderStroke(1.dp, if (sel) colors.primaryButtonFill else colors.border),
                                        modifier = Modifier.clickable {
                                            pinLen = len
                                            pinDraft = ""
                                            errorMsg = null
                                        }
                                    ) {
                                        Text(
                                            text = "$len Digits",
                                            color = if (sel) colors.primaryButtonContent else colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                        VaultNumericPinPad(
                            pinValue = pinDraft,
                            targetLength = pinLen,
                            onPinChange = { pinDraft = it; errorMsg = null },
                            onComplete = { entered ->
                                val err = VaultCredentialValidation.validatePin(entered, pinLen)
                                if (err != null) {
                                    errorMsg = err
                                    pinDraft = ""
                                    return@VaultNumericPinPad
                                }
                                if (step == 1) {
                                    firstSecret = entered
                                    pinDraft = ""
                                    errorMsg = null
                                    step = 2
                                } else {
                                    if (entered == firstSecret) {
                                        onSaveCredential(entered, VaultAuthMode.PIN)
                                        onDismiss()
                                    } else {
                                        errorMsg = "PINs do not match. Try again."
                                        pinDraft = ""
                                    }
                                }
                            }
                        )
                    }
                    else -> {
                        Text(
                            text = if (step == 1) "Supports letters (A-Z), numbers (0-9), and symbols (@#\$!&*)" else "Re-enter your password to confirm",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                        )
                        VaultStrongPasswordInput(
                            value = pwDraft,
                            onValueChange = { pwDraft = it; errorMsg = null },
                            label = if (step == 1) "Password (letters, numbers & symbols)" else "Confirm Password",
                            isVisible = pwVisible,
                            onToggleVisibility = { pwVisible = !pwVisible },
                            showStrengthMeter = step == 1
                        )
                    }
                }

                errorMsg?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color(0xFFF87171),
                            fontWeight = FontWeight.Medium
                        ),
                        textAlign = TextAlign.Center
                    )
                }
            }
        },
        confirmButton = {
            if (step == 0 || mode == VaultAuthMode.PASSWORD) {
                Button(
                    onClick = {
                        when {
                            step == 0 -> {
                                if (onVerifyCurrent(currentAttempt)) {
                                    step = 1
                                    errorMsg = null
                                } else {
                                    errorMsg = "Incorrect passcode"
                                }
                            }
                            step == 1 -> {
                                val err = VaultCredentialValidation.validateStrongPassword(pwDraft)
                                if (err != null) {
                                    errorMsg = err
                                } else {
                                    firstSecret = pwDraft
                                    pwDraft = ""
                                    errorMsg = null
                                    step = 2
                                }
                            }
                            else -> {
                                if (pwDraft == firstSecret) {
                                    onSaveCredential(pwDraft, VaultAuthMode.PASSWORD)
                                    onDismiss()
                                } else {
                                    errorMsg = "Passwords do not match"
                                }
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) {
                    Text(if (step < 2) "Next" else "Save")
                }
            }
        },
        dismissButton = {
            Row {
                if (step == 2 && mode == VaultAuthMode.PATTERN) {
                    TextButton(onClick = { step = 1; firstSecret = ""; errorMsg = null }) {
                        Text("Redraw")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        },
        shape = RoundedCornerShape(AppRadii.cardLarge),
        containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.cardFill,
        modifier = Modifier.border(
            1.dp,
            if (!colors.isDark) Color(0x1F000000) else colors.border,
            RoundedCornerShape(AppRadii.cardLarge)
        )
    )
}
