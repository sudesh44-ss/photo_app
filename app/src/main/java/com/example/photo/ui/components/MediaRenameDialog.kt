package com.example.photo.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.ingestion.MediaRenameRepository
import com.example.photo.engine.ingestion.RenameValidationResult
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay

/**
 * Frosted Liquid Glass rename modal for photos and videos:
 * - Pre-selects full filename stem without touching the locked `.extension` badge
 * - Requests focus + raises IME keyboard automatically on open
 * - Validates empty names, illegal OS characters (`/\:*?"<>|`), and folder duplicate collisions
 */
@Composable
fun MediaRenameDialog(
    currentFilename: String,
    existingSiblingNames: Set<String> = emptySet(),
    title: String = "Rename file",
    onConfirmRename: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val split = remember(currentFilename) { MediaRenameRepository.splitFilename(currentFilename) }
    var draftValue by remember(currentFilename) {
        mutableStateOf(
            TextFieldValue(
                text = split.baseName,
                selection = TextRange(0, split.baseName.length)
            )
        )
    }
    var hasEdited by remember(currentFilename) { mutableStateOf(false) }

    val validation = remember(currentFilename, draftValue.text, existingSiblingNames) {
        MediaRenameRepository.validateRenameInput(
            currentFilename = currentFilename,
            draftBaseName = draftValue.text,
            existingSiblingNamesInFolder = existingSiblingNames,
            allowNoOp = false
        )
    }
    val validResult = validation as? RenameValidationResult.Valid
    val showInlineError = hasEdited && validation is RenameValidationResult.Invalid &&
        draftValue.text.trim() != split.baseName
    val inlineErrorMessage = if (showInlineError) {
        (validation as RenameValidationResult.Invalid).errorMessage
    } else {
        null
    }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(currentFilename) {
        delay(80)
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {
        }
    }

    val dialogContainer = if (colors.isDark) Color(0xF0101015) else colors.surfaceElevated
    val dialogBorder = if (colors.isDark) Color(0x36FFFFFF) else colors.borderSubtle
    val errorColor = Color(0xFFEF4444)

    GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(AppRadii.cardLarge),
        tonalElevation = 0.dp,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DriveFileRenameOutline,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        },
        title = {
            Text(
                text = title,
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "File extension stays locked to keep media metadata, AI indexing, and face tags intact.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = draftValue,
                        onValueChange = { updated ->
                            hasEdited = true
                            val clamped = if (updated.text.length > MediaRenameRepository.MAX_BASE_NAME_LENGTH) {
                                updated.copy(text = updated.text.take(MediaRenameRepository.MAX_BASE_NAME_LENGTH))
                            } else {
                                updated
                            }
                            draftValue = clamped
                        },
                        singleLine = true,
                        isError = showInlineError,
                        placeholder = {
                            Text("Enter filename", color = colors.textSecondary.copy(alpha = 0.6f))
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (validResult != null) {
                                    onConfirmRename(validResult.cleanedBaseName)
                                }
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = if (showInlineError) errorColor else colors.textPrimary,
                            unfocusedBorderColor = if (showInlineError) errorColor else dialogBorder,
                            errorBorderColor = errorColor,
                            cursorColor = colors.textPrimary
                        )
                    )
                    if (split.extensionWithDot.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.cardFill,
                            border = BorderStroke(1.dp, dialogBorder)
                        ) {
                            Text(
                                text = split.extensionWithDot,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
                if (inlineErrorMessage != null) {
                    Text(
                        text = inlineErrorMessage,
                        color = errorColor,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (validResult != null) {
                        onConfirmRename(validResult.cleanedBaseName)
                    }
                },
                enabled = validResult != null,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent
                )
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            GlimpseSecondaryDialogButton(
                text = "Cancel",
                onClick = onDismiss
            )
        }
    )
}
