package com.example.photo.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
 * Mandatory, non-dismissible 2-step first-launch onboarding dialog (NO Skip button):
 * - Step 1: Enter Name (`Next ->` enabled only when trimmed name is non-empty).
 * - Step 2: Pick Greeting Vibe (`Auto (Smart)`, `+ Custom`, or scrollable 5-column emoji grid).
 */
@Composable
fun OnboardingGreetingDialog(
    initialName: String = "",
    initialEmojiMode: String = GreetingProvider.EMOJI_MODE_AUTO,
    initialCustomEmoji: String = GreetingProvider.DEFAULT_CUSTOM_EMOJI,
    onComplete: (name: String, emojiMode: String, customEmoji: String) -> Unit
) {
    val colors = LocalAppColors.current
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
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceElevated.copy(alpha = 0.96f),
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f))
        ) {
            val accentColor = MaterialTheme.colorScheme.primary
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
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Welcome to Glimpse!",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            ),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "What should we call you?",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = colors.textSecondary
                            ),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            placeholder = {
                                Text(
                                    text = "Your name (e.g. Sudesh)",
                                    color = colors.textSecondary.copy(alpha = 0.65f)
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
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
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = colors.border,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                cursorColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = { step = 1 },
                            enabled = trimmedName.isNotEmpty(),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White,
                                disabledContainerColor = colors.border.copy(alpha = 0.5f),
                                disabledContentColor = colors.textSecondary.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                text = "Next →",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                } else {
                    GreetingEmojiPickerContent(
                        title = "Pick your vibe!",
                        subtitle = "Choose a greeting emoji for ${nameInput.trim()}",
                        selectedMode = selectedMode,
                        selectedEmoji = selectedEmoji,
                        showCustomInput = showCustomInput,
                        customInput = customInput,
                        primaryLabel = "Get Started",
                        secondaryLabel = "← Back",
                        onSelectAuto = {
                            selectedMode = GreetingProvider.EMOJI_MODE_AUTO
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
                            } else if (selectedMode == GreetingProvider.EMOJI_MODE_CUSTOM) {
                                selectedEmoji = ""
                            }
                        },
                        onSelectEmoji = { emoji ->
                            selectedMode = GreetingProvider.EMOJI_MODE_CUSTOM
                            selectedEmoji = emoji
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
    val colors = LocalAppColors.current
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
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceElevated.copy(alpha = 0.96f),
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f))
        ) {
            GreetingEmojiPickerContent(
                title = "Greeting Emoji",
                subtitle = "Pick Auto (Smart) or your favorite emoji",
                selectedMode = selectedMode,
                selectedEmoji = selectedEmoji,
                showCustomInput = showCustomInput,
                customInput = customInput,
                primaryLabel = "Save",
                secondaryLabel = "Cancel",
                onSelectAuto = {
                    selectedMode = GreetingProvider.EMOJI_MODE_AUTO
                    showCustomInput = false
                },
                onToggleCustom = {
                    showCustomInput = !showCustomInput
                },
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
    val colors = LocalAppColors.current
    var nameInput by remember { mutableStateOf(currentName) }
    val trimmed = nameInput.trim()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 380.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceElevated.copy(alpha = 0.96f),
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp)
            ) {
                Text(
                    text = "Your Name",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Displayed inside your Home greeting.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.textSecondary
                    )
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = { Text("Your name (e.g. Sudesh)") },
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
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(text = "Cancel", color = colors.textPrimary)
                    }
                    Button(
                        onClick = { onSave(trimmed) },
                        enabled = trimmed.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                            disabledContainerColor = colors.border.copy(alpha = 0.5f),
                            disabledContentColor = colors.textSecondary.copy(alpha = 0.6f)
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
    title: String,
    subtitle: String,
    selectedMode: String?,
    selectedEmoji: String,
    showCustomInput: Boolean,
    customInput: String,
    primaryLabel: String,
    secondaryLabel: String,
    onSelectAuto: () -> Unit,
    onToggleCustom: () -> Unit,
    onCustomInputChange: (String) -> Unit,
    onSelectEmoji: (String) -> Unit,
    onSecondaryClick: () -> Unit,
    onPrimaryClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val isAutoSelected = selectedMode == GreetingProvider.EMOJI_MODE_AUTO
    val canConfirm = isAutoSelected ||
        (selectedMode == GreetingProvider.EMOJI_MODE_CUSTOM && selectedEmoji.isNotBlank())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            ),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(
                color = colors.textSecondary
            ),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))

        // Top action pills: Auto (Smart) + Custom
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onSelectAuto),
                shape = RoundedCornerShape(14.dp),
                color = if (isAutoSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    colors.background.copy(alpha = 0.6f)
                },
                border = BorderStroke(
                    width = if (isAutoSelected) 1.5.dp else 1.dp,
                    color = if (isAutoSelected) MaterialTheme.colorScheme.primary else colors.border
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "✨ Auto (Smart)",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = if (isAutoSelected) MaterialTheme.colorScheme.primary else colors.textPrimary
                        )
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onToggleCustom),
                shape = RoundedCornerShape(14.dp),
                color = if (showCustomInput) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    colors.background.copy(alpha = 0.6f)
                },
                border = BorderStroke(
                    width = if (showCustomInput) 1.5.dp else 1.dp,
                    color = if (showCustomInput) MaterialTheme.colorScheme.primary else colors.border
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
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = if (showCustomInput) MaterialTheme.colorScheme.primary else colors.textPrimary
                        )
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
                            text = "Type any single emoji (e.g. 😎)",
                            color = colors.textSecondary.copy(alpha = 0.65f)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Scrollable 5-column emoji grid
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.background.copy(alpha = 0.45f))
                .border(1.dp, colors.border.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(GreetingProvider.onboardingEmojis) { emoji ->
                    val isSelected = selectedMode == GreetingProvider.EMOJI_MODE_CUSTOM &&
                        selectedEmoji == emoji
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                else Color.Transparent
                            )
                            .border(
                                width = if (isSelected) 2.dp else 0.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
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
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onSecondaryClick,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .weight(0.9f)
                    .height(48.dp)
            ) {
                Text(
                    text = secondaryLabel,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Button(
                onClick = onPrimaryClick,
                enabled = canConfirm,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    disabledContainerColor = colors.border.copy(alpha = 0.5f),
                    disabledContentColor = colors.textSecondary.copy(alpha = 0.6f)
                ),
                modifier = Modifier
                    .weight(1.2f)
                    .height(48.dp)
            ) {
                Text(
                    text = primaryLabel,
                    fontWeight = FontWeight.SemiBold
                )
            }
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
