package com.example.photo.ui.components

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.VaultLockTarget
import com.example.photo.data.VaultSecurityManager
import com.example.photo.engine.security.BiometricUnlockHelper
import com.example.photo.engine.security.VaultAuthMode
import com.example.photo.engine.security.VaultCredentialValidation
import com.example.photo.engine.security.VaultPromptKind
import com.example.photo.engine.security.findFragmentActivity
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors

enum class VaultPasscodeAction {
    SET_UNIFIED,
    CHANGE_UNIFIED,
    REMOVE_UNIFIED,
    SET_FOLDERS,
    CHANGE_FOLDERS,
    REMOVE_FOLDERS,
    SET_PHOTOS,
    CHANGE_PHOTOS,
    REMOVE_PHOTOS,
    SET_DECOY,
    CHANGE_DECOY,
    REMOVE_DECOY
}

/**
 * Vault Passcode Settings Modal Sheet with Liquid Glass styling.
 * Allows user to toggle between a unified password and separate passwords for Folders & Photos,
 * and configure/change/remove passcodes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultPasscodeSettingsSheet(
    useSamePassword: Boolean,
    hasUnifiedPassword: Boolean,
    hasFoldersPassword: Boolean,
    hasPhotosPassword: Boolean,
    hasDecoyPassword: Boolean = false,
    onToggleUseSamePassword: (Boolean) -> Unit,
    onActionClick: (VaultPasscodeAction) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = LocalAppColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = AppRadii.xl, topEnd = AppRadii.xl),
        containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.cardFill,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = if (!colors.isDark) Color(0x26000000) else colors.border
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
                .verticalScroll(rememberScrollState())
        ) {
            // Header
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
                    Text(
                        text = "Vault Passcode Lock",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 19.sp,
                            color = colors.textPrimary
                        )
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Close",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Secure your hidden folders and hidden photos with passcode protection. Choose a single master passcode or configure separate passcodes for folders and photos.",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colors.textSecondary,
                    lineHeight = 18.sp
                )
            )

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // Master Toggle Card
            val cardShape = RoundedCornerShape(AppRadii.cardLarge)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(colors.cardFillBrush)
                    .border(1.dp, colors.cardBorderBrush, cardShape)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Use Same Password for Both",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (useSamePassword) {
                                "Single passcode protects both Hidden Folders and Hidden Photos"
                            } else {
                                "Independent passcodes for Hidden Folders and Hidden Photos"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    GlassToggle(
                        checked = useSamePassword,
                        onCheckedChange = onToggleUseSamePassword
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            if (useSamePassword) {
                // Unified Password Management Card
                VaultTargetControlCard(
                    title = "Unified Vault Passcode",
                    description = if (hasUnifiedPassword) {
                        "Passcode active — required to view hidden folders or photos"
                    } else {
                        "No passcode set. Hidden content can be viewed without a passcode."
                    },
                    icon = AppIcons.Lock,
                    isActive = hasUnifiedPassword,
                    onSet = { onActionClick(VaultPasscodeAction.SET_UNIFIED) },
                    onChange = { onActionClick(VaultPasscodeAction.CHANGE_UNIFIED) },
                    onRemove = { onActionClick(VaultPasscodeAction.REMOVE_UNIFIED) }
                )
            } else {
                // Separate Passwords: Folders Card
                VaultTargetControlCard(
                    title = "Hidden Folders Passcode",
                    description = if (hasFoldersPassword) {
                        "Passcode active — required to view hidden folders"
                    } else {
                        "No passcode set for folders"
                    },
                    icon = AppIcons.FolderLock,
                    isActive = hasFoldersPassword,
                    onSet = { onActionClick(VaultPasscodeAction.SET_FOLDERS) },
                    onChange = { onActionClick(VaultPasscodeAction.CHANGE_FOLDERS) },
                    onRemove = { onActionClick(VaultPasscodeAction.REMOVE_FOLDERS) }
                )

                Spacer(modifier = Modifier.height(AppSpacing.md))

                // Separate Passwords: Photos Card
                VaultTargetControlCard(
                    title = "Hidden Photos Passcode",
                    description = if (hasPhotosPassword) {
                        "Passcode active — required to view hidden photos"
                    } else {
                        "No passcode set for photos"
                    },
                    icon = AppIcons.VisibilityOff,
                    isActive = hasPhotosPassword,
                    onSet = { onActionClick(VaultPasscodeAction.SET_PHOTOS) },
                    onChange = { onActionClick(VaultPasscodeAction.CHANGE_PHOTOS) },
                    onRemove = { onActionClick(VaultPasscodeAction.REMOVE_PHOTOS) }
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            // Decoy / Fake Vault Passcode Card
            VaultTargetControlCard(
                title = "Decoy Vault Passcode",
                description = if (hasDecoyPassword) {
                    "Active — alternate PIN unlocks an empty Decoy Vault (0 hidden items)"
                } else {
                    "Set an alternate Decoy PIN that opens an empty fake vault under duress"
                },
                icon = AppIcons.ShieldPlus,
                isActive = hasDecoyPassword,
                onSet = { onActionClick(VaultPasscodeAction.SET_DECOY) },
                onChange = { onActionClick(VaultPasscodeAction.CHANGE_DECOY) },
                onRemove = { onActionClick(VaultPasscodeAction.REMOVE_DECOY) }
            )

            Spacer(modifier = Modifier.height(AppSpacing.xxl))
        }
    }
}

/**
 * Reusable card displaying target lock state and Set / Change / Remove actions.
 */
@Composable
private fun VaultTargetControlCard(
    title: String,
    description: String,
    icon: ImageVector,
    isActive: Boolean,
    onSet: () -> Unit,
    onChange: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = LocalAppColors.current
    val cardShape = RoundedCornerShape(AppRadii.cardLarge)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, cardShape)
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconRing(
                    icon = icon,
                    size = 40.dp,
                    iconSize = 18.dp
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        // Status pill badge
                        val badgeBg = if (isActive) Color(0x2610B981) else Color(0x1A6B7280)
                        val badgeFg = if (isActive) Color(0xFF10B981) else colors.textMuted
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(badgeBg)
                                .border(1.dp, badgeFg.copy(alpha = 0.3f), CircleShape)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isActive) "Active" else "Off",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = badgeFg
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!isActive) {
                GlassPrimaryButton(
                    text = "Set Passcode",
                    onClick = onSet,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassSecondaryButton(
                        text = "Change",
                        onClick = onChange,
                        modifier = Modifier.weight(1f)
                    )
                    GlassSecondaryButton(
                        text = "Remove",
                        onClick = onRemove,
                        isDestructive = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Liquid Glass Passcode Action Dialog for Setting, Changing, or Removing a passcode.
 */
@Composable
fun VaultPasscodeActionDialog(
    action: VaultPasscodeAction,
    onConfirmSet: (newPasscode: String) -> Unit,
    onConfirmChange: (currentPasscode: String, newPasscode: String) -> Boolean,
    onConfirmRemove: (currentPasscode: String) -> Boolean,
    onValidateNewPasscode: ((VaultPasscodeAction, String) -> String?)? = null,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current

    val isSet = action in listOf(
        VaultPasscodeAction.SET_UNIFIED,
        VaultPasscodeAction.SET_FOLDERS,
        VaultPasscodeAction.SET_PHOTOS,
        VaultPasscodeAction.SET_DECOY
    )
    val isChange = action in listOf(
        VaultPasscodeAction.CHANGE_UNIFIED,
        VaultPasscodeAction.CHANGE_FOLDERS,
        VaultPasscodeAction.CHANGE_PHOTOS,
        VaultPasscodeAction.CHANGE_DECOY
    )
    val isRemove = action in listOf(
        VaultPasscodeAction.REMOVE_UNIFIED,
        VaultPasscodeAction.REMOVE_FOLDERS,
        VaultPasscodeAction.REMOVE_PHOTOS,
        VaultPasscodeAction.REMOVE_DECOY
    )

    val targetTitle = when (action) {
        VaultPasscodeAction.SET_UNIFIED, VaultPasscodeAction.CHANGE_UNIFIED, VaultPasscodeAction.REMOVE_UNIFIED -> "Unified Vault"
        VaultPasscodeAction.SET_FOLDERS, VaultPasscodeAction.CHANGE_FOLDERS, VaultPasscodeAction.REMOVE_FOLDERS -> "Hidden Folders"
        VaultPasscodeAction.SET_PHOTOS, VaultPasscodeAction.CHANGE_PHOTOS, VaultPasscodeAction.REMOVE_PHOTOS -> "Hidden Photos"
        VaultPasscodeAction.SET_DECOY, VaultPasscodeAction.CHANGE_DECOY, VaultPasscodeAction.REMOVE_DECOY -> "Decoy Vault"
    }

    val dialogTitle = when {
        isSet -> "Set Passcode — $targetTitle"
        isChange -> "Change Passcode — $targetTitle"
        else -> "Remove Passcode — $targetTitle"
    }

    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    var showCurrentPassword by remember { mutableStateOf(false) }
    var showNewPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun handleConfirm() {
        errorMessage = null

        if (isRemove) {
            if (currentPassword.isBlank()) {
                errorMessage = "Please enter your current passcode"
                return
            }
            val success = onConfirmRemove(currentPassword)
            if (!success) {
                errorMessage = "Incorrect current passcode"
            } else {
                onDismiss()
            }
            return
        }

        if (isChange) {
            if (currentPassword.isBlank()) {
                errorMessage = "Please enter your current passcode"
                return
            }
        }

        if (newPassword.length < 4) {
            errorMessage = "Passcode must be at least 4 characters"
            return
        }

        if (newPassword != confirmPassword) {
            errorMessage = "Passcodes do not match"
            return
        }

        val customError = onValidateNewPasscode?.invoke(action, newPassword)
        if (!customError.isNullOrBlank()) {
            errorMessage = customError
            return
        }

        if (isChange) {
            val success = onConfirmChange(currentPassword, newPassword)
            if (!success) {
                errorMessage = "Incorrect current passcode"
            } else {
                onDismiss()
            }
        } else {
            onConfirmSet(newPassword)
            onDismiss()
        }
    }

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = dialogTitle,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                )
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isRemove) {
                    Text(
                        text = "Enter your current passcode to disable lock protection for $targetTitle.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary,
                            lineHeight = 18.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (isChange || isRemove) {
                    PasscodeInputField(
                        value = currentPassword,
                        onValueChange = { currentPassword = it; errorMessage = null },
                        label = "Current Passcode",
                        isPasswordVisible = showCurrentPassword,
                        onToggleVisibility = { showCurrentPassword = !showCurrentPassword },
                        imeAction = if (isRemove) ImeAction.Done else ImeAction.Next,
                        onImeAction = { if (isRemove) handleConfirm() }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (isSet || isChange) {
                    PasscodeInputField(
                        value = newPassword,
                        onValueChange = { newPassword = it; errorMessage = null },
                        label = if (isChange) "New Passcode" else "Enter Passcode",
                        isPasswordVisible = showNewPassword,
                        onToggleVisibility = { showNewPassword = !showNewPassword },
                        imeAction = ImeAction.Next
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    PasscodeInputField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it; errorMessage = null },
                        label = "Confirm Passcode",
                        isPasswordVisible = showConfirmPassword,
                        onToggleVisibility = { showConfirmPassword = !showConfirmPassword },
                        imeAction = ImeAction.Done,
                        onImeAction = { handleConfirm() }
                    )
                }

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color(0xFFF87171),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { handleConfirm() },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRemove) Color(0xFFF87171) else colors.primaryButtonFill,
                    contentColor = if (isRemove) Color.White else colors.primaryButtonContent
                )
            ) {
                Text(
                    text = if (isRemove) "Remove" else "Confirm",
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary
                )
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

/**
 * Reusable password text field with toggleable eye visibility.
 */
@Composable
private fun PasscodeInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isPasswordVisible: Boolean,
    onToggleVisibility: () -> Unit,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {}
) {
    val colors = LocalAppColors.current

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
        visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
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
                    imageVector = if (isPasswordVisible) AppIcons.Visibility else AppIcons.VisibilityOff,
                    contentDescription = if (isPasswordVisible) "Hide passcode" else "Show passcode",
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
}

/**
 * Multi-Mode Liquid Glass Unlock Dialog supporting Screen Lock, 3x3 Pattern,
 * 4/6-digit Number PIN, Strong Password, Biometric Fingerprint, and Face Scan.
 */
@Composable
fun VaultUnlockDialog(
    target: VaultLockTarget,
    onUnlockAttempt: (enteredPasscode: String) -> Boolean,
    onUnlockSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val securityManager = remember(context) { VaultSecurityManager.getInstance(context) }

    val primaryMode by securityManager.primaryAuthMode.collectAsState()
    val pinLength by securityManager.pinLengthPreference.collectAsState()
    val fingerprintEnabled by securityManager.fingerprintUnlockEnabled.collectAsState()
    val faceScanEnabled by securityManager.faceScanUnlockEnabled.collectAsState()

    var passcode by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var patternError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val keyguardLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            securityManager.unlockTargetWithVerifiedSystemAuth(target)
            onUnlockSuccess()
            onDismiss()
        } else {
            errorMessage = "Screen Lock verification cancelled"
        }
    }

    val fallbackLabel = when (primaryMode) {
        VaultAuthMode.PATTERN -> "Use Pattern"
        VaultAuthMode.PIN -> "Use PIN"
        VaultAuthMode.PASSWORD -> "Use Password"
        else -> "Use Screen Lock"
    }

    fun triggerSystemPrompt(kind: VaultPromptKind) {
        val subtitle = when (kind) {
            VaultPromptKind.FINGERPRINT -> "Touch the fingerprint sensor to unlock Vault"
            VaultPromptKind.FACE_SCAN -> "Look at front camera to unlock Vault"
            VaultPromptKind.SCREEN_LOCK -> "Verify your phone Screen Lock to unlock Vault"
        }
        BiometricUnlockHelper.requestVaultAuthentication(
            context = context,
            activity = activity,
            kind = kind,
            title = if (target == VaultLockTarget.FOLDERS) "Unlock Hidden Folders" else "Unlock Hidden Vault",
            subtitle = subtitle,
            fallbackButtonText = fallbackLabel,
            onLaunchKeyguardCredentialIntent = { keyguardLauncher.launch(it) },
            onFallbackRequested = {},
            onSuccess = {
                securityManager.unlockTargetWithVerifiedSystemAuth(target)
                onUnlockSuccess()
                onDismiss()
            },
            onFailure = { err ->
                errorMessage = err
            }
        )
    }

    // Automatically launch Biometric / Face Scan / Screen Lock prompt on open when active
    LaunchedEffect(primaryMode, fingerprintEnabled, faceScanEnabled) {
        when {
            fingerprintEnabled || primaryMode == VaultAuthMode.BIOMETRIC ->
                triggerSystemPrompt(VaultPromptKind.FINGERPRINT)
            faceScanEnabled || primaryMode == VaultAuthMode.FACE_SCAN ->
                triggerSystemPrompt(VaultPromptKind.FACE_SCAN)
            primaryMode == VaultAuthMode.SCREEN_LOCK ->
                triggerSystemPrompt(VaultPromptKind.SCREEN_LOCK)
        }
    }

    val targetTitle = when (target) {
        VaultLockTarget.FOLDERS -> "Unlock Hidden Folders"
        VaultLockTarget.PHOTOS -> "Unlock Hidden Vault"
    }

    fun submitSecret(attempt: String): Boolean {
        if (attempt.isBlank()) {
            errorMessage = "Please complete verification"
            return false
        }
        val success = onUnlockAttempt(attempt)
        if (success) {
            onUnlockSuccess()
            onDismiss()
        } else {
            errorMessage = when (primaryMode) {
                VaultAuthMode.PATTERN -> "Incorrect pattern. Try again."
                VaultAuthMode.PIN -> "Incorrect PIN. Try again."
                else -> "Incorrect password. Please try again."
            }
        }
        return success
    }

    val showCustomCredentialInput = primaryMode.requiresCustomCredential ||
        securityManager.isTargetPasswordConfigured(target) &&
        primaryMode !in setOf(VaultAuthMode.SCREEN_LOCK, VaultAuthMode.BIOMETRIC, VaultAuthMode.FACE_SCAN)

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            GlassIconRing(
                icon = AppIcons.Lock,
                size = 46.dp,
                iconSize = 22.dp
            )
        },
        title = {
            Text(
                text = targetTitle,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                )
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    primaryMode == VaultAuthMode.PATTERN -> {
                        Text(
                            text = "Draw your 3×3 Vault Pattern to continue.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                            ),
                            textAlign = TextAlign.Center
                        )
                        VaultPatternGridCanvas(
                            isError = patternError,
                            onPatternCompleted = { nodes ->
                                val encoded = VaultCredentialValidation.encodePattern(nodes)
                                patternError = !submitSecret(encoded)
                            },
                            modifier = Modifier.size(220.dp)
                        )
                    }
                    primaryMode == VaultAuthMode.PIN -> {
                        Text(
                            text = "Enter your $pinLength-digit Vault PIN.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                            ),
                            textAlign = TextAlign.Center
                        )
                        VaultNumericPinPad(
                            pinValue = passcode,
                            targetLength = pinLength,
                            onPinChange = {
                                passcode = it
                                errorMessage = null
                            },
                            onComplete = { entered ->
                                if (!submitSecret(entered)) {
                                    passcode = ""
                                }
                            }
                        )
                    }
                    primaryMode == VaultAuthMode.PASSWORD || showCustomCredentialInput -> {
                        Text(
                            text = "Enter your Vault password to continue.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                            ),
                            textAlign = TextAlign.Center
                        )
                        PasscodeInputField(
                            value = passcode,
                            onValueChange = {
                                passcode = it
                                errorMessage = null
                            },
                            label = "Password",
                            isPasswordVisible = isPasswordVisible,
                            onToggleVisibility = { isPasswordVisible = !isPasswordVisible },
                            imeAction = ImeAction.Done,
                            onImeAction = { submitSecret(passcode) }
                        )
                    }
                    else -> {
                        Text(
                            text = "Verify your identity to access protected Vault content.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Quick action triggers for Screen Lock / Fingerprint / Face Scan
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (fingerprintEnabled || primaryMode == VaultAuthMode.BIOMETRIC) {
                        OutlinedButton(
                            onClick = { triggerSystemPrompt(VaultPromptKind.FINGERPRINT) },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Icon(Icons.Outlined.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Fingerprint", fontSize = 12.sp)
                        }
                    }
                    if (faceScanEnabled || primaryMode == VaultAuthMode.FACE_SCAN) {
                        OutlinedButton(
                            onClick = { triggerSystemPrompt(VaultPromptKind.FACE_SCAN) },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Icon(Icons.Outlined.Face, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Face Scan", fontSize = 12.sp)
                        }
                    }
                    if (primaryMode == VaultAuthMode.SCREEN_LOCK) {
                        OutlinedButton(
                            onClick = { triggerSystemPrompt(VaultPromptKind.SCREEN_LOCK) },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Icon(Icons.Outlined.PhonelinkLock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Screen Lock", fontSize = 12.sp)
                        }
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color(0xFFF87171),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        textAlign = TextAlign.Center
                    )
                }
            }
        },
        confirmButton = {
            if (primaryMode == VaultAuthMode.PASSWORD || (showCustomCredentialInput && primaryMode != VaultAuthMode.PATTERN && primaryMode != VaultAuthMode.PIN)) {
                Button(
                    onClick = { submitSecret(passcode) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) {
                    Text(
                        text = "Unlock",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary
                )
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
