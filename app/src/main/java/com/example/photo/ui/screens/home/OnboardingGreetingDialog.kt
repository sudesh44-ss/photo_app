package com.example.photo.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.photo.ui.theme.LocalAppColors
import java.text.BreakIterator

/**
 * Explicit high-contrast color tokens for Light & Dark modes so text can never become invisible
 * (no white-on-white or dark-on-dark mismatches).
 */
private data class OnboardingPalette(
    val cardBg: Color,
    val cardBorder: Color,
    val primaryText: Color,
    val subtitleText: Color,
    val tileBg: Color,
    val tileBorder: Color,
    val selectedBorder: Color,
    val selectedBg: Color,
    val primaryBtnBg: Color,
    val primaryBtnText: Color,
    val disabledBtnBg: Color,
    val disabledBtnText: Color,
    val secondaryText: Color
)

@Composable
private fun rememberOnboardingPalette(): OnboardingPalette {
    val isDark = LocalAppColors.current.isDark
    return remember(isDark) {
        if (isDark) {
            OnboardingPalette(
                cardBg = Color(0xFF1C1C22),
                cardBorder = Color(0x1FFFFFFF),
                primaryText = Color(0xFFF5F5F7),
                subtitleText = Color(0xFFA0A3AD),
                tileBg = Color(0xFF282830),
                tileBorder = Color(0xFF3E3E4A),
                selectedBorder = Color(0xFF4A90E2),
                selectedBg = Color(0x264A90E2),
                primaryBtnBg = Color(0xFFFFFFFF),
                primaryBtnText = Color(0xFF111114),
                disabledBtnBg = Color(0xFF8E9199).copy(alpha = 0.30f),
                disabledBtnText = Color(0xFF8E9199).copy(alpha = 0.70f),
                secondaryText = Color(0xFFE5E7EB)
            )
        } else {
            OnboardingPalette(
                cardBg = Color(0xFFF4F5F7),
                cardBorder = Color(0x14000000),
                primaryText = Color(0xFF111114),
                subtitleText = Color(0xFF5A5D66),
                tileBg = Color(0xFFFFFFFF),
                tileBorder = Color(0xFFDADCE0),
                selectedBorder = Color(0xFF4A90E2),
                selectedBg = Color(0x264A90E2),
                primaryBtnBg = Color(0xFF111114),
                primaryBtnText = Color(0xFFFFFFFF),
                disabledBtnBg = Color(0xFF8E9199).copy(alpha = 0.30f),
                disabledBtnText = Color(0xFF8E9199).copy(alpha = 0.70f),
                secondaryText = Color(0xFF111114)
            )
        }
    }
}

/**
 * Mandatory, non-dismissible 2-step first-launch onboarding dialog (NO Skip button):
 * - Step 1: Enter Name (`Next ->` enabled only when trimmed name is non-empty).
 * - Step 2: Pick Greeting Vibe (`Auto (Smart)`, `+ Custom`, or individual 4-column emoji tiles).
 */
@Composable
fun OnboardingGreetingDialog(
    initialName: String = "",
    initialEmojiMode: String = GreetingProvider.EMOJI_MODE_AUTO,
    initialCustomEmoji: String = GreetingProvider.DEFAULT_CUSTOM_EMOJI,
    onComplete: (name: String, emojiMode: String, customEmoji: String) -> Unit
) {
    val palette = rememberOnboardingPalette()
    var step by remember { mutableIntStateOf(0) }
    var nameInput by remember { mutableStateOf(initialName) }
    var selectedMode by remember { mutableStateOf<String?>(null) }
    var selectedEmoji by remember { mutableStateOf(initialCustomEmoji.ifBlank { "" }) }
    var showCustomInput by remember { mutableStateOf(false) }
    var customInput by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = { /* Mandatory onboarding: cannot dismiss */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .widthIn(max = 400.dp),
            shape = RoundedCornerShape(28.dp),
            color = palette.cardBg,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, palette.cardBorder)
        ) {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                            (slideOutHorizontally { -it / 3 } + fadeOut())
                    } else {
                        (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                            (slideOutHorizontally { it / 3 } + fadeOut())
                    }
                },
                label = "onboarding_step"
            ) { currentStep ->
                if (currentStep == 0) {
                    val trimmedName = nameInput.trim()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Welcome to Glimpse!",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.primaryText,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "What should we call you?",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                            color = palette.subtitleText,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            placeholder = {
                                Text(
                                    text = "Your name",
                                    color = palette.subtitleText
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = {
                                    if (trimmedName.isNotEmpty()) step = 1
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = palette.tileBg,
                                unfocusedContainerColor = palette.tileBg,
                                focusedBorderColor = palette.selectedBorder,
                                unfocusedBorderColor = palette.tileBorder,
                                focusedTextColor = palette.primaryText,
                                unfocusedTextColor = palette.primaryText,
                                cursorColor = palette.selectedBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { step = 1 },
                                enabled = trimmedName.isNotEmpty(),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primaryBtnBg,
                                    contentColor = palette.primaryBtnText,
                                    disabledContainerColor = palette.disabledBtnBg,
                                    disabledContentColor = palette.disabledBtnText
                                ),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Text(
                                    text = "Next →",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        OnboardingPaginationDots(activeIndex = 0, activeColor = palette.primaryText)
                    }
                } else {
                    GreetingEmojiPickerContent(
                        palette = palette,
                        title = "Pick your vibe!",
                        subtitle = "Choose an emoji for your greeting",
                        selectedMode = selectedMode,
                        selectedEmoji = selectedEmoji,
                        showCustomInput = showCustomInput,
                        customInput = customInput,
                        primaryLabel = if (selectedMode == GreetingProvider.EMOJI_MODE_CUSTOM && selectedEmoji.isNotBlank()) {
                            "Get Started"
                        } else {
                            "Auto Get Started"
                        },
                        secondaryLabel = "← Back",
                        showDots = true,
                        onSelectAuto = {
                            selectedMode = GreetingProvider.EMOJI_MODE_AUTO
                            selectedEmoji = ""
                            customInput = ""
                            showCustomInput = false
                        },
                        onToggleCustom = {
                            showCustomInput = !showCustomInput
                            if (showCustomInput && customInput.isNotBlank()) {
                                selectedMode = GreetingProvider.EMOJI_MODE_CUSTOM
                                selectedEmoji = firstGrapheme(customInput)
                            }
                        },
                        onCustomInputChange = { raw ->
                            val single = firstGrapheme(raw)
                            customInput = single
                            if (single.isNotBlank()) {
                                selectedMode = GreetingProvider.EMOJI_MODE_CUSTOM
                                selectedEmoji = single
                            } else {
                                selectedEmoji = ""
                                selectedMode = GreetingProvider.EMOJI_MODE_AUTO
                            }
                        },
                        onSelectEmoji = { emoji ->
                            if (selectedMode == GreetingProvider.EMOJI_MODE_CUSTOM && selectedEmoji == emoji) {
                                selectedMode = GreetingProvider.EMOJI_MODE_AUTO
                                selectedEmoji = ""
                            } else {
                                selectedMode = GreetingProvider.EMOJI_MODE_CUSTOM
                                selectedEmoji = emoji
                            }
                            showCustomInput = false
                        },
                        onSecondaryClick = { step = 0 },
                        onPrimaryClick = {
                            val finalMode = selectedMode ?: initialEmojiMode
                            val finalEmoji = if (finalMode == GreetingProvider.EMOJI_MODE_CUSTOM) {
                                selectedEmoji.trim().ifBlank { GreetingProvider.DEFAULT_CUSTOM_EMOJI }
                            } else {
                                initialCustomEmoji.ifBlank { GreetingProvider.DEFAULT_CUSTOM_EMOJI }
                            }
                            onComplete(nameInput.trim(), finalMode, finalEmoji)
                        }
                    )
                }
            }
        }
    }
}

/**
 * Reusable emoji picker modal opened from `Settings -> Appearance -> Home Greeting -> Greeting Emoji`.
 */
@Composable
fun GreetingEmojiPickerDialog(
    currentMode: String,
    currentCustomEmoji: String,
    onDismiss: () -> Unit,
    onSave: (emojiMode: String, customEmoji: String) -> Unit
) {
    val palette = rememberOnboardingPalette()
    var selectedMode by remember { mutableStateOf<String?>(currentMode) }
    var selectedEmoji by remember { mutableStateOf(currentCustomEmoji) }
    var showCustomInput by remember { mutableStateOf(false) }
    var customInput by remember {
        mutableStateOf(
            if (currentMode == GreetingProvider.EMOJI_MODE_CUSTOM &&
                currentCustomEmoji !in GreetingProvider.onboardingEmojis
            ) {
                currentCustomEmoji
            } else {
                ""
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .widthIn(max = 400.dp),
            shape = RoundedCornerShape(28.dp),
            color = palette.cardBg,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, palette.cardBorder)
        ) {
            GreetingEmojiPickerContent(
                palette = palette,
                title = "Greeting Emoji",
                subtitle = "Choose an emoji for your greeting",
                selectedMode = selectedMode,
                selectedEmoji = selectedEmoji,
                showCustomInput = showCustomInput,
                customInput = customInput,
                primaryLabel = "Save",
                secondaryLabel = "Cancel",
                showDots = false,
                onSelectAuto = {
                    selectedMode = GreetingProvider.EMOJI_MODE_AUTO
                    showCustomInput = false
                },
                onToggleCustom = { showCustomInput = !showCustomInput },
                onCustomInputChange = { raw ->
                    val single = firstGrapheme(raw)
                    customInput = single
                    if (single.isNotBlank()) {
                        selectedMode = GreetingProvider.EMOJI_MODE_CUSTOM
                        selectedEmoji = single
                    } else if (selectedMode == GreetingProvider.EMOJI_MODE_CUSTOM) {
                        selectedEmoji = ""
                    }
                },
                onSelectEmoji = { emoji ->
                    selectedMode = GreetingProvider.EMOJI_MODE_CUSTOM
                    selectedEmoji = emoji
                    showCustomInput = false
                },
                onSecondaryClick = onDismiss,
                onPrimaryClick = {
                    val finalMode = selectedMode ?: GreetingProvider.EMOJI_MODE_AUTO
                    val finalEmoji = if (finalMode == GreetingProvider.EMOJI_MODE_CUSTOM) {
                        selectedEmoji.trim().ifBlank { GreetingProvider.DEFAULT_CUSTOM_EMOJI }
                    } else {
                        currentCustomEmoji.ifBlank { GreetingProvider.DEFAULT_CUSTOM_EMOJI }
                    }
                    onSave(finalMode, finalEmoji)
                }
            )
        }
    }
}

/**
 * Quick rename dialog opened from `Settings -> Appearance -> Home Greeting -> Your Name`.
 */
@Composable
fun GreetingNameEditDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val palette = rememberOnboardingPalette()
    var nameInput by remember { mutableStateOf(currentName) }
    val trimmed = nameInput.trim()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .widthIn(max = 380.dp),
            shape = RoundedCornerShape(28.dp),
            color = palette.cardBg,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, palette.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Text(
                    text = "Your Name",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.primaryText
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Displayed inside your Home greeting.",
                    fontSize = 13.sp,
                    color = palette.subtitleText
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = {
                        Text(
                            text = "Your name",
                            color = palette.subtitleText
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (trimmed.isNotEmpty()) onSave(trimmed)
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.tileBg,
                        unfocusedContainerColor = palette.tileBg,
                        focusedBorderColor = palette.selectedBorder,
                        unfocusedBorderColor = palette.tileBorder,
                        focusedTextColor = palette.primaryText,
                        unfocusedTextColor = palette.primaryText,
                        cursorColor = palette.selectedBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, palette.tileBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(text = "Cancel", color = palette.secondaryText)
                    }
                    Button(
                        onClick = { onSave(trimmed) },
                        enabled = trimmed.isNotEmpty(),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primaryBtnBg,
                            contentColor = palette.primaryBtnText,
                            disabledContainerColor = palette.disabledBtnBg,
                            disabledContentColor = palette.disabledBtnText
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(text = "Save", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun GreetingEmojiPickerContent(
    palette: OnboardingPalette,
    title: String,
    subtitle: String,
    selectedMode: String?,
    selectedEmoji: String,
    showCustomInput: Boolean,
    customInput: String,
    primaryLabel: String,
    secondaryLabel: String,
    showDots: Boolean,
    onSelectAuto: () -> Unit,
    onToggleCustom: () -> Unit,
    onCustomInputChange: (String) -> Unit,
    onSelectEmoji: (String) -> Unit,
    onSecondaryClick: () -> Unit,
    onPrimaryClick: () -> Unit
) {
    val isAutoSelected = selectedMode == GreetingProvider.EMOJI_MODE_AUTO
    val canConfirm = isAutoSelected ||
        (selectedMode == GreetingProvider.EMOJI_MODE_CUSTOM && selectedEmoji.isNotBlank())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = palette.primaryText,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            fontSize = 14.sp,
            color = palette.subtitleText,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Top 2 Special Pills: Auto (Smart) + Custom
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onSelectAuto),
                shape = RoundedCornerShape(14.dp),
                color = if (isAutoSelected) palette.selectedBg else palette.tileBg,
                border = BorderStroke(
                    width = if (isAutoSelected) 2.dp else 1.dp,
                    color = if (isAutoSelected) palette.selectedBorder else palette.tileBorder
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "✨ Auto (Smart)",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isAutoSelected) palette.selectedBorder else palette.primaryText
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onToggleCustom),
                shape = RoundedCornerShape(14.dp),
                color = if (showCustomInput) palette.selectedBg else palette.tileBg,
                border = BorderStroke(
                    width = if (showCustomInput) 2.dp else 1.dp,
                    color = if (showCustomInput) palette.selectedBorder else palette.tileBorder
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (customInput.isNotBlank() && !isAutoSelected &&
                            selectedEmoji == customInput
                        ) {
                            "+ Custom ($customInput)"
                        } else {
                            "+ Custom"
                        },
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (showCustomInput) palette.selectedBorder else palette.primaryText
                    )
                }
            }
        }

        AnimatedVisibility(visible = showCustomInput) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = customInput,
                    onValueChange = onCustomInputChange,
                    placeholder = {
                        Text(
                            text = "Type any single emoji",
                            color = palette.subtitleText
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.tileBg,
                        unfocusedContainerColor = palette.tileBg,
                        focusedBorderColor = palette.selectedBorder,
                        unfocusedBorderColor = palette.tileBorder,
                        focusedTextColor = palette.primaryText,
                        unfocusedTextColor = palette.primaryText,
                        cursorColor = palette.selectedBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Individual rounded square emoji tiles directly on the dialog surface (NO big grey box)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
        ) {
            items(GreetingProvider.onboardingEmojis) { emoji ->
                val isSelected = selectedMode == GreetingProvider.EMOJI_MODE_CUSTOM &&
                    selectedEmoji == emoji
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) palette.selectedBg else palette.tileBg)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) palette.selectedBorder else palette.tileBorder,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onSelectEmoji(emoji) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emoji,
                        fontSize = 24.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onSecondaryClick) {
                Text(
                    text = secondaryLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.secondaryText
                )
            }
            Button(
                onClick = onPrimaryClick,
                enabled = canConfirm,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.primaryBtnBg,
                    contentColor = palette.primaryBtnText,
                    disabledContainerColor = palette.disabledBtnBg,
                    disabledContentColor = palette.disabledBtnText
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                modifier = Modifier.height(44.dp)
            ) {
                AnimatedContent(
                    targetState = primaryLabel,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "onboardingPrimaryBtnLabel"
                ) { label ->
                    Text(
                        text = label,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (showDots) {
            Spacer(modifier = Modifier.height(14.dp))
            OnboardingPaginationDots(activeIndex = 1, activeColor = palette.primaryText)
        }
    }
}

@Composable
private fun OnboardingPaginationDots(
    activeIndex: Int,
    activeColor: Color
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(2) { index ->
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(
                        if (index == activeIndex) activeColor
                        else activeColor.copy(alpha = 0.30f)
                    )
            )
        }
    }
}

/**
 * Extracts only the first Unicode grapheme cluster so multi-codepoint emojis (flags, skin tones, ZWJ) stay intact.
 */
private fun firstGrapheme(input: String): String {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return ""
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(trimmed)
    val end = iterator.next()
    return if (end != BreakIterator.DONE) trimmed.substring(0, end) else trimmed.take(2)
}
