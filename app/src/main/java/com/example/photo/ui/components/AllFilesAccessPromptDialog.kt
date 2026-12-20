package com.example.photo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.LocalAppColors

/**
 * Clean one-time Frosted Liquid Glass prompt inviting the user to grant Android's
 * `All Files Access` (`MANAGE_EXTERNAL_STORAGE`) once so editing, renaming, and organizing
 * photos runs instantaneously without repeated system confirmation popups (`103423.jpg`).
 */
@Composable
fun AllFilesAccessOneTimePromptDialog(
    onGrantOnce: () -> Unit,
    onContinueWithStandard: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Allow Seamless Editing & Rename",
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Granting All Files Access once lets Glimpse rename, save edits, and organize photos instantly without repeated Android \"Allow Glimpse to modify this photo?\" popups.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Text(
                    text = "You can change or revoke this anytime in Android Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onGrantOnce,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent
                )
            ) {
                Text("Allow Once")
            }
        },
        dismissButton = {
            TextButton(onClick = onContinueWithStandard) {
                Text("Use System Prompt", color = colors.textSecondary)
            }
        }
    )
}
