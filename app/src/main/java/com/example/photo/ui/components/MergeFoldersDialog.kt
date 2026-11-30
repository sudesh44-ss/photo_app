package com.example.photo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors

data class FolderOption(
    val id: String,
    val name: String,
    val itemCount: Int = 0
)

@Composable
fun MergeFoldersDialog(
    selectedFolders: List<FolderOption>,
    onConfirmMerge: (targetId: String?, newFolderName: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    var selectedTargetId by remember { mutableStateOf<String?>(selectedFolders.firstOrNull()?.id) }
    var newFolderName by remember { mutableStateOf("") }
    var isNewFolderSelected by remember { mutableStateOf(false) }

    val canMerge = (isNewFolderSelected && newFolderName.isNotBlank()) || (!isNewFolderSelected && selectedTargetId != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppIcons.Merge,
                    contentDescription = null,
                    tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Merge ${selectedFolders.size} Folders",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                    )
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Choose a destination folder, or enter a new folder name. All items will be consolidated.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary,
                        fontSize = 13.sp
                    )
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Options list: Pick one of the selected folders
                Text(
                    text = "Destination Folder:",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))

                selectedFolders.forEach { folder ->
                    val isChosen = !isNewFolderSelected && selectedTargetId == folder.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(AppRadii.card))
                            .background(
                                if (isChosen) {
                                    if (!colors.isDark) Color(0x14000000) else Color(0x24FFFFFF)
                                } else Color.Transparent
                            )
                            .border(
                                width = 1.dp,
                                color = if (isChosen) {
                                    if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF)
                                } else colors.border,
                                shape = RoundedCornerShape(AppRadii.card)
                            )
                            .clickable {
                                selectedTargetId = folder.id
                                isNewFolderSelected = false
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (isChosen) {
                                            Modifier.background(if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF))
                                        } else {
                                            Modifier.border(1.dp, colors.border, CircleShape)
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isChosen) {
                                    Icon(
                                        imageVector = AppIcons.Check,
                                        contentDescription = null,
                                        tint = if (!colors.isDark) Color.White else Color.Black,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Text(
                                text = folder.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Text(
                            text = "${folder.itemCount} items",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (!colors.isDark) Color(0xFF6B7280) else colors.textSecondary,
                                fontSize = 11.sp
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Option: Enter New Folder Name
                Text(
                    text = "Or create a new folder:",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = {
                        newFolderName = it
                        if (it.isNotBlank()) {
                            isNewFolderSelected = true
                        }
                    },
                    placeholder = {
                        Text(
                            text = "New combined folder name...",
                            color = if (!colors.isDark) Color(0xFF9CA3AF) else colors.textMuted
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadii.card),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                        unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                        focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                        unfocusedBorderColor = if (isNewFolderSelected && newFolderName.isNotBlank()) {
                            if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF)
                        } else colors.border,
                        focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                        unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                        cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isNewFolderSelected && newFolderName.isNotBlank()) {
                        onConfirmMerge(null, newFolderName.trim())
                    } else if (selectedTargetId != null) {
                        onConfirmMerge(selectedTargetId, null)
                    }
                },
                enabled = canMerge,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent,
                    disabledContainerColor = colors.primaryButtonFill.copy(alpha = 0.3f),
                    disabledContentColor = colors.primaryButtonContent.copy(alpha = 0.3f)
                ),
                shape = RoundedCornerShape(AppRadii.card)
            ) {
                Text("Merge", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary)
            }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF121214) else Color(0xFF1A1D21)
    )
}
