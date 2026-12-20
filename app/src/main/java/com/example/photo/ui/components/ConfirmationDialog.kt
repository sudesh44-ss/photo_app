package com.example.photo.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors

/**
 * High-legibility Frosted Liquid Glass Confirmation Dialog with backdrop blur (`API 31+`)
 * and dynamic theme tokens.
 */
@Composable
fun ConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String = "Confirm",
    dismissLabel: String = "Cancel",
    isDestructive: Boolean = false,
    icon: ImageVector? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val confirmBg = if (isDestructive) Color(0xFFEF4444) else colors.primaryButtonFill
    val confirmFg = if (isDestructive) Color.White else colors.primaryButtonContent

    GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        icon = if (icon != null) {
            {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isDestructive) Color(0xFFF87171) else colors.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        } else null,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    color = colors.textSecondary
                )
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = confirmBg,
                    contentColor = confirmFg
                )
            ) {
                Text(confirmLabel, fontWeight = FontWeight.SemiBold, color = confirmFg)
            }
        },
        dismissButton = {
            GlimpseSecondaryDialogButton(
                text = dismissLabel,
                onClick = onDismiss
            )
        },
        shape = RoundedCornerShape(AppRadii.cardLarge)
    )
}
