package com.example.photo.ui.screens.creative

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.ai.AiStudioKeyStore
import com.example.photo.engine.ai.GeminiPromptExtractorService
import com.example.photo.engine.ai.PromptKeyValidationResult
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/**
 * Frosted Liquid Glass **Google AI Studio API Key Setup Bottom Sheet** following Glimpse's
 * local-only BYOK encrypted storage pattern:
 * - Step 1: Direct link to `aistudio.google.com/apikey`
 * - Step 2: Encrypted key paste + `GET models/gemini-2.5-flash` live validation before saving.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PromptStudioApiKeySheet(
    keyStore: AiStudioKeyStore,
    hasExistingKey: Boolean,
    onDismiss: () -> Unit,
    onKeyVerifiedSaved: () -> Unit,
    onKeyCleared: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val sheetFill = if (isDark) Color(0xF50B0B0E) else Color(0xFFFFFFFF)
    val cardBg = if (isDark) Color(0xFF15161B) else Color(0xFFF3F4F6)
    val cardBorder = if (isDark) Color(0x28FFFFFF) else Color(0x18000000)
    val accentCyan = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)

    val initialSavedKey = remember(keyStore, hasExistingKey) { keyStore.getApiKey().orEmpty() }
    var keyDraft by remember(initialSavedKey) { mutableStateOf(initialSavedKey) }
    var isKeyVisible by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val specularBorder = Brush.verticalGradient(
        listOf(
            if (isDark) Color(0x40FFFFFF) else Color(0x22000000),
            if (isDark) Color(0x10FFFFFF) else Color(0x0A000000)
        )
    )

    ModalBottomSheet(
        onDismissRequest = { if (!isVerifying) onDismiss() },
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.62f),
        dragHandle = null
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(sheetShape)
                .background(sheetFill)
                .border(1.dp, specularBorder, sheetShape)
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.20f))
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accentCyan.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = accentCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Google AI Studio Setup",
                        color = colors.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Encrypted on-device storage • Direct Gemini 3.5 Flash Lite access",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            // Step 1: Link to Google AI Studio
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(AiStudioKeyStore.AI_STUDIO_KEY_URL))
                            )
                        }
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Surface(shape = CircleShape, color = accentCyan.copy(alpha = 0.16f)) {
                        Text(
                            text = "1",
                            color = accentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Get free API Key from Google AI Studio (aistudio.google.com)",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Sign in -> Create API Key -> Copy AIzaSy... token",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open Google AI Studio",
                        tint = accentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Step 2: Encrypted Input + Paste + Verify
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(shape = CircleShape, color = accentCyan.copy(alpha = 0.16f)) {
                            Text(
                                text = "2",
                                color = accentCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = "Paste & verify your API key",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = {
                            keyDraft = it
                            errorMessage = null
                        },
                        singleLine = true,
                        visualTransformation = if (isKeyVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        placeholder = {
                            Text(
                                text = "Paste AI Studio API Key (AIzaSy...)",
                                color = colors.textSecondary,
                                fontSize = 13.sp
                            )
                        },
                        trailingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                if (keyDraft.isNotEmpty()) {
                                    IconButton(
                                        onClick = { isKeyVisible = !isKeyVisible },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isKeyVisible) {
                                                Icons.Outlined.VisibilityOff
                                            } else {
                                                Icons.Outlined.Visibility
                                            },
                                            contentDescription = if (isKeyVisible) "Hide key" else "Show key",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    Surface(
                                        onClick = {
                                            keyDraft = ""
                                            errorMessage = null
                                        },
                                        shape = CircleShape,
                                        color = Color(0xFFEF4444).copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear key",
                                                tint = Color(0xFFEF4444),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "Clear",
                                                color = Color(0xFFEF4444),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                            if (clipText.isNotBlank()) {
                                                keyDraft = clipText.trim()
                                                errorMessage = null
                                            } else {
                                                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        shape = CircleShape,
                                        color = accentCyan.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, accentCyan.copy(alpha = 0.38f))
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.ContentPaste,
                                                contentDescription = "Paste API Key",
                                                tint = accentCyan,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "Paste",
                                                color = accentCyan,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentCyan,
                            unfocusedBorderColor = cardBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage!!,
                            color = Color(0xFFEF4444),
                            fontSize = 11.sp
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            enabled = !isVerifying,
                            onClick = onDismiss,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, cardBorder),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp)
                        ) {
                            Text("Cancel", color = colors.textPrimary, fontSize = 12.sp)
                        }

                        Button(
                            enabled = keyDraft.isNotBlank() && !isVerifying,
                            onClick = {
                                scope.launch {
                                    isVerifying = true
                                    errorMessage = null
                                    when (val res = GeminiPromptExtractorService.verifyApiKey(keyDraft)) {
                                        is PromptKeyValidationResult.Valid -> {
                                            keyStore.saveApiKey(keyDraft)
                                            Toast.makeText(context, "API Key Connected", Toast.LENGTH_SHORT).show()
                                            onKeyVerifiedSaved()
                                        }
                                        is PromptKeyValidationResult.Invalid -> {
                                            errorMessage = res.message
                                        }
                                    }
                                    isVerifying = false
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentCyan,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(vertical = 11.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isVerifying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Verifying...", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Outlined.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Verify & Save Key", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (hasExistingKey) {
                        TextButton(
                            enabled = !isVerifying,
                            onClick = {
                                keyStore.clearApiKey()
                                Toast.makeText(context, "API key removed", Toast.LENGTH_SHORT).show()
                                onKeyCleared()
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Disconnect Saved Key", color = Color(0xFFEF4444), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
