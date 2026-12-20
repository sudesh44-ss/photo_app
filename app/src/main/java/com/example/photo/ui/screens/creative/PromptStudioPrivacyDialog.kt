package com.example.photo.ui.screens.creative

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.photo.ui.theme.LocalAppColors

object PromptStudioPrivacyDefaults {
    const val TITLE = "Privacy Notice: Cloud AI Processing"
    const val BODY =
        "Your selected reference image is sent directly to Google AI Studio using your own API key to extract style prompts. Avoid uploading private or sensitive photos."
    const val DONT_SHOW_AGAIN_LABEL = "Don't show this again (I understand)"
}

/**
 * Frosted Liquid Glass **Privacy Warning Dialog** displayed on entering Prompt Studio or before
 * selecting/analyzing a reference image whenever `showPromptStudioPrivacyNotice` is `true`.
 */
@Composable
fun PromptStudioPrivacyDialog(
    onCancelGoBack: () -> Unit,
    onContinue: (dontShowAgain: Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val dialogFill = if (isDark) Color(0xF50B0B0E) else Color(0xFFFFFFFF)
    val subCardFill = if (isDark) Color(0xFF15161B) else Color(0xFFF3F4F6)
    val borderBrush = Brush.verticalGradient(
        listOf(
            if (isDark) Color(0x4DFFFFFF) else Color(0x28000000),
            if (isDark) Color(0x14FFFFFF) else Color(0x10000000)
        )
    )
    val accentAmber = Color(0xFFF59E0B)
    val accentCyan = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    var dontShowAgain by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onCancelGoBack,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        androidx.compose.runtime.SideEffect {
            if (window != null) {
                window.setDimAmount(if (isDark) 0.72f else 0.45f)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    runCatching {
                        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        window.setBackgroundBlurRadius(com.example.photo.ui.components.GlimpseGlassTokens.WINDOW_BLUR_RADIUS_PX)
                    }
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = com.example.photo.ui.components.GlimpseGlassTokens.dialogContainerColor(isDark),
            border = BorderStroke(1.dp, borderBrush),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accentAmber.copy(alpha = 0.16f))
                            .border(1.dp, accentAmber.copy(alpha = 0.40f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = accentAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = PromptStudioPrivacyDefaults.TITLE,
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = subCardFill,
                    border = BorderStroke(1.dp, if (isDark) Color(0x22FFFFFF) else Color(0x16000000))
                ) {
                    Text(
                        text = PromptStudioPrivacyDefaults.BODY,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { dontShowAgain = !dontShowAgain }
                        .padding(vertical = 2.dp)
                ) {
                    Checkbox(
                        checked = dontShowAgain,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(
                            checkedColor = accentCyan,
                            uncheckedColor = colors.textSecondary,
                            checkmarkColor = Color.White
                        )
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = PromptStudioPrivacyDefaults.DONT_SHOW_AGAIN_LABEL,
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 16.sp,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onCancelGoBack,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (isDark) Color(0x28FFFFFF) else Color(0x20000000)),
                        contentPadding = PaddingValues(vertical = 11.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Cancel",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = { onContinue(dontShowAgain) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentCyan,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(vertical = 11.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Continue",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
